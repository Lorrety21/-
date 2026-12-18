import com.google.gson.Gson;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class Spektr {
    record Track(int id,String title,String artist,String genre,int seconds) {}
    static String url,user,password;
    static String setting(String name,String fallback) {
        return System.getenv().getOrDefault(name,fallback);
    }
    static Connection db() throws SQLException {
        return DriverManager.getConnection(url,user,password);
    }
    static byte[] catalog() throws SQLException {
        var list=new ArrayList<Track>();
        try(var conn=db();var query=conn.createStatement();
            var data=query.executeQuery("SELECT id,title,artist,genre,seconds FROM tracks ORDER BY id")) {
            while(data.next()) list.add(new Track(data.getInt(1),data.getString(2),
                data.getString(3),data.getString(4),data.getInt(5)));
        }
        return new Gson().toJson(list).getBytes(UTF_8);
    }

    // One byte interval, including open-ended and suffix requests.
    static long[] range(String header,long size) {
        if(header==null) return new long[]{0,size-1};
        if(!header.matches("bytes=[0-9]*-[0-9]*")) return null;
        var parts=header.substring(6).split("-", -1);
        try {
            if(parts[0].isEmpty()) {
                long n=Long.parseLong(parts[1]);
                return n>0 ? new long[]{Math.max(0,size-n),size-1} : null;
            }
            long start=Long.parseLong(parts[0]);
            long end=parts[1].isEmpty()?size-1:Math.min(size-1,Long.parseLong(parts[1]));
            return start<=end ? new long[]{start,end} : null;
        } catch(NumberFormatException e) { return null; }
    }

    static void send(HttpExchange ex,Path file,String type) throws IOException {
        if(!Files.isRegularFile(file)) { ex.sendResponseHeaders(404,-1); return; }
        var h=ex.getResponseHeaders();
        long size=Files.size(file);
        h.set("Content-Type",type);
        h.set("Accept-Ranges","bytes");
        String header=ex.getRequestHeaders().getFirst("Range");
        long[] r=range(header,size);
        if(r==null) {
            h.set("Content-Range","bytes */"+size);
            ex.sendResponseHeaders(416,-1);
            return;
        }
        if(header!=null) h.set("Content-Range","bytes "+r[0]+"-"+r[1]+"/"+size);
        long length=r[1]-r[0]+1;
        h.set("Content-Length",Long.toString(length));
        int status=header==null?200:206;
        if(ex.getRequestMethod().equals("HEAD")) { ex.sendResponseHeaders(status,-1); return; }
        ex.sendResponseHeaders(status,length);
        try(var source=FileChannel.open(file); var output=Channels.newChannel(ex.getResponseBody())) {
            for(long pos=r[0];pos<=r[1];) {
                long n=source.transferTo(pos,r[1]-pos+1,output);
                if(n<=0) break;
                pos+=n;
            }
        }
    }

    static void serve(HttpExchange ex) throws IOException {
        try(ex) {
            String path=ex.getRequestURI().getPath();
            if(!Set.of("GET","HEAD").contains(ex.getRequestMethod())) {
                ex.sendResponseHeaders(405,-1);
                return;
            }
            switch(path) {
                case "/api/tracks" -> {
                    try {
                        var body=catalog();
                        ex.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
                        ex.getResponseHeaders().set("Cache-Control","no-store");
                        if(ex.getRequestMethod().equals("HEAD")) ex.sendResponseHeaders(200,-1);
                        else {
                            ex.sendResponseHeaders(200,body.length);
                            ex.getResponseBody().write(body);
                        }
                    } catch(SQLException e) {
                        System.err.println("MySQL: "+e.getSQLState());
                        ex.sendResponseHeaders(503,-1);
                    }
                }
                case "/" -> send(ex,Path.of("web/index.html"),"text/html; charset=utf-8");
                case "/style.css" -> send(ex,Path.of("web/style.css"),"text/css");
                case "/app.js" -> send(ex,Path.of("web/app.js"),"text/javascript; charset=utf-8");
                default -> {
                    if(path.matches("/audio/[0-9]{3}\\.mp3")) send(ex,Path.of(path.substring(1)),"audio/mpeg");
                    else if(path.matches("/img/(mix)?[0-9]{1,3}\\.webp")) send(ex,Path.of(path.substring(1)),"image/webp");
                    else ex.sendResponseHeaders(404,-1);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        user=setting("DB_USER","root");
        password=System.getenv("DB_PASSWORD");
        if(password==null) {
            var field=new javax.swing.JPasswordField(20);
            if(javax.swing.JOptionPane.showConfirmDialog(null,field,"Пароль MySQL для "+user,
                javax.swing.JOptionPane.OK_CANCEL_OPTION)!=0) return;
            password=new String(field.getPassword());
        }
        url=setting("DB_URL","jdbc:mysql://127.0.0.1:3306/spektr?createDatabaseIfNotExist=true&connectTimeout=3000&socketTimeout=5000");
        if(!"0".equals(System.getenv("INIT_DB"))) {
            try(var conn=db();var sql=conn.createStatement()) {
                for(String cmd:Files.readString(Path.of("catalog.sql")).split(";"))
                    if(!cmd.isBlank()) sql.execute(cmd);
            }
        }
        var server=HttpServer.create(new InetSocketAddress(setting("BIND","127.0.0.1"),3000),0);
        server.createContext("/",Spektr::serve);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        System.out.println("Спектр • http://localhost:3000");
    }
}
