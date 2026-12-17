import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Store {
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
        try (var in = Store.class.getResourceAsStream("/"+name)) {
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

    static void configure() throws Exception {
        password = System.getenv("DB_PASSWORD");
        var props = new Properties();
        if (Files.exists(Path.of(".env"))) {
            try (var file = Files.newBufferedReader(Path.of(".env"))) { props.load(file); }
            if (password == null) password = props.getProperty("DB_PASSWORD");
        }
        dbUser = System.getenv().getOrDefault("DB_USER",props.getProperty("DB_USER", password == null ? "root" : "investor"));
    }
    static void initialize() throws Exception {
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


    static long login(String email,String password) throws Exception {
            try (var db=connect(); var rs=sql(db,"SELECT * FROM accounts WHERE email=?",email).executeQuery()) {
                require(rs.next() && password!=null && MessageDigest.isEqual(rs.getBytes("password_hash"),
                    hash(password,rs.getBytes("salt"))),"Неверная почта или пароль");
                return rs.getLong("id");
            }
    }

    static void profile(long id,Input in) throws Exception {
        try(var db=connect()) {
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
    }

    record Account(String name,String phone,String email,long cash,Map<String,Long> amounts) {}
    static Account state(long id) throws SQLException {
        try(var db=connect()) {
                    var amounts=new TreeMap<String,Long>();
                    try (var rows=sql(db,"SELECT * FROM holdings WHERE account_id=? AND quantity>0",id).executeQuery()) {
                        while(rows.next()) amounts.put(rows.getString("currency"),rows.getLong("quantity"));
                    }
                    try (var rs=sql(db,"SELECT * FROM accounts WHERE id=?",id).executeQuery()) {
                        require(rs.next(),"Аккаунт не найден");
                return new Account(rs.getString("full_name"), rs.getString("phone"),
                    rs.getString("email"), rs.getLong("cash"), amounts);
            }
        }
    }
}
