import com.google.gson.Gson;
import com.sun.net.httpserver.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class Main {
    static final Gson JSON = new Gson();
    static final Map<String,Long> sessions = new ConcurrentHashMap<>();
    static final Map<String,Integer> rates = new LinkedHashMap<>();
    static final Random random = new Random();
    static final SecureRandom secure = new SecureRandom();
    static String password, dbUser;

    static Connection connect() throws SQLException {
        return DriverManager.getConnection(
            System.getenv().getOrDefault("DB_URL","jdbc:mysql://127.0.0.1:3306/investments?connectTimeout=4000&createDatabaseIfNotExist=true"),
            dbUser, password);
    }

    static String resource(String name) throws Exception {
        try (var in = Main.class.getResourceAsStream("/"+name)) {
            return new String(Objects.requireNonNull(in).readAllBytes(), UTF_8);
        }
    }

    static byte[] hash(String value, byte[] salt) throws Exception {
        var spec = new PBEKeySpec(value.toCharArray(), salt, 600000, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    }

    static PreparedStatement sql(Connection db, String query, Object... args) throws SQLException {
        var ps = db.prepareStatement(query);
        for (int i=0; i<args.length; i++) ps.setObject(i+1,args[i]);
        return ps;
    }

    static void initialize() throws Exception {
        password = System.getenv("DB_PASSWORD");
        var props = new Properties();
        if (Files.exists(Path.of(".env"))) {
            try (var file = Files.newBufferedReader(Path.of(".env"))) { props.load(file); }
            if (password == null) password = props.getProperty("DB_PASSWORD");
        }
        dbUser = System.getenv().getOrDefault("DB_USER",props.getProperty("DB_USER", password == null ? "root" : "investor"));
        if (password == null) {
            if (System.console() != null) {
                char[] input = System.console().readPassword("MySQL (%s): ", dbUser);
                if (input != null) password = new String(input);
            } else if (!java.awt.GraphicsEnvironment.isHeadless()) {
                var field = new javax.swing.JPasswordField(24);
                int result = javax.swing.JOptionPane.showConfirmDialog(null, field,
                    "Пароль MySQL для " + dbUser, javax.swing.JOptionPane.OK_CANCEL_OPTION);
                if (result == javax.swing.JOptionPane.OK_OPTION) password = new String(field.getPassword());
            }
            if (password == null) throw new IllegalStateException("Пароль MySQL не указан. Задайте DB_PASSWORD.");
        }
        try (var db=connect(); var st=db.createStatement()) {
            for (String part : resource("schema.sql").split(";"))
                if (!part.isBlank()) st.execute(part);
            try (var rs=st.executeQuery("SELECT id FROM accounts LIMIT 1")) {
                if (!rs.next()) {
                    byte[] salt=secure.generateSeed(16);
                    sql(db,"INSERT INTO accounts(full_name,phone,email,salt,password_hash) VALUES(?,?,?,?,?)",
                        "Анна Иванова","+7 900 000 00 00","demo@example.com",salt,hash("Invest2026",salt)).executeUpdate();
                }
            }
        }
    }

    static synchronized void tick() {
        rates.replaceAll((key,price) -> Math.max(100,price+random.nextInt(201)-100));
    }

    static synchronized Map<String,Integer> quotes() { return new LinkedHashMap<>(rates); }

    static void require(boolean valid,String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    record Input(String email,String password,String name,String phone,String currency,int quantity,int price) {}

    static void trade(Connection db,long id,Input in) throws SQLException {
        int n=in.quantity;
        require(n!=0 && Math.abs((long)n)<=1000000,"Укажите от 1 до 1 000 000 единиц");
        require(in.price>0 && Objects.equals(quotes().get(in.currency),in.price),"Курс изменился. Повторите сделку");
        db.setAutoCommit(false);
        try {
            long cost=(long)n*in.price;
            require(sql(db,"UPDATE accounts SET cash=cash-? WHERE id=? AND cash>=?",cost,id,cost)
                .executeUpdate()==1,"Недостаточно рублей");
            if (n>0) {
                sql(db,"INSERT INTO holdings VALUES(?,?,?) ON DUPLICATE KEY UPDATE quantity=quantity+?",
                    id,in.currency,n,n).executeUpdate();
            } else {
                require(sql(db,"UPDATE holdings SET quantity=quantity+? WHERE account_id=? AND currency=? AND quantity>=?",
                    n,id,in.currency,-n).executeUpdate()==1,"Недостаточно валюты");
            }
            sql(db,"INSERT INTO trades(account_id,currency,quantity,price) VALUES(?,?,?,?)",
                id,in.currency,n,in.price).executeUpdate();
            db.commit();
        } catch (SQLException | RuntimeException e) {
            db.rollback();
            throw e;
        }
    }

    static Object api(HttpExchange ex,String path,Input in) throws Exception {
        String token=Objects.toString(ex.getRequestHeaders().getFirst("Authorization"),"");
        if (path.equals("/logout")) { sessions.remove(token); return Map.of(); }
        if (path.equals("/login")) {
            try (var db=connect(); var rs=sql(db,"SELECT * FROM accounts WHERE email=?",in.email).executeQuery()) {
                require(rs.next() && in.password!=null && MessageDigest.isEqual(rs.getBytes("password_hash"),
                    hash(in.password,rs.getBytes("salt"))),"Неверная почта или пароль");
                String key=UUID.randomUUID().toString();
                sessions.put(key,rs.getLong("id"));
                return Map.of("token",key);
            }
        }
        Long id=sessions.get(token);
        require(id!=null,"Войдите в систему");
        if (path.equals("/quotes")) return quotes();
        try (var db=connect()) {
            switch(path) {
                case "/trade" -> trade(db,id,in);
                case "/profile" -> {
                    require(in.name!=null && !in.name.isBlank() && in.name.length()<=120,"Проверьте ФИО");
                    require(in.phone!=null && in.phone.matches("[+0-9 ()-]{7,32}") &&
                        in.phone.replaceAll("[^0-9]","").length()>=7,"Проверьте телефон");
                    require(in.email!=null && in.email.length()<=150 && in.email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"),"Проверьте почту");
                    if (in.password==null || in.password.isEmpty()) {
                        sql(db,"UPDATE accounts SET full_name=?,phone=?,email=? WHERE id=?",
                            in.name,in.phone,in.email,id).executeUpdate();
                    } else {
                        require(in.password.length()>=8,"Пароль от 8 символов");
                        byte[] salt=secure.generateSeed(16);
                        sql(db,"UPDATE accounts SET full_name=?,phone=?,email=?,salt=?,password_hash=? WHERE id=?",
                            in.name,in.phone,in.email,salt,hash(in.password,salt),id).executeUpdate();
                    }
                }
                case "/state" -> {
                    var amounts=new TreeMap<String,Long>();
                    try (var rows=sql(db,"SELECT * FROM holdings WHERE account_id=? AND quantity>0",id).executeQuery()) {
                        while(rows.next()) amounts.put(rows.getString("currency"),rows.getLong("quantity"));
                    }
                    try (var rs=sql(db,"SELECT * FROM accounts WHERE id=?",id).executeQuery()) {
                        require(rs.next(),"Аккаунт не найден");
                        return Map.of("name",rs.getString("full_name"),"phone",rs.getString("phone"),
                            "email",rs.getString("email"),"cash",rs.getLong("cash"),"amounts",amounts);
                    }
                }
                default -> throw new IllegalArgumentException("Неизвестный запрос");
            }
            return Map.of("ok",true);
        }
    }

    static void handle(HttpExchange ex) throws java.io.IOException {
        int status=200;
        String body;
        String path=ex.getRequestURI().getPath();
        boolean page=path.equals("/");
        try {
            if (page) body=resource("index.html");
            else {
                require(ex.getRequestMethod().equals("POST"),"Требуется POST");
                var input=JSON.fromJson(new String(ex.getRequestBody().readNBytes(8192),UTF_8),Input.class);
                require(input!=null,"Нет данных");
                body=JSON.toJson(api(ex,path,input));
            }
        } catch (IllegalArgumentException e) {
            status=400; body=JSON.toJson(Map.of("error",e.getMessage()));
        } catch (SQLIntegrityConstraintViolationException e) {
            status=409; body=JSON.toJson(Map.of("error","Почта уже занята"));
        } catch (Exception e) {
            status=500; body=JSON.toJson(Map.of("error","Ошибка обработки запроса"));
            System.err.println(e.getClass().getName());
        }
        byte[] bytes=body.getBytes(UTF_8);
        ex.getResponseHeaders().set("Content-Type",(page?"text/html":"application/json")+"; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control","no-store");
        ex.sendResponseHeaders(status,bytes.length);
        try (var out=ex.getResponseBody()) { out.write(bytes); }
    }

    public static void main(String[] args) throws Exception {
        initialize();
        rates.put("USD",9000); rates.put("EUR",9900); rates.put("CNY",1250); rates.put("GBP",11500);
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",8080),0);
        server.createContext("/",Main::handle);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(Main::tick,2,2,TimeUnit.SECONDS);
        System.out.println("MySQL подключён. http://127.0.0.1:8080");
    }
}
