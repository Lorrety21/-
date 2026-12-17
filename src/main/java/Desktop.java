import javafx.animation.*;
import javafx.application.*;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.*;
import javafx.geometry.Pos;
import javafx.scene.*;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.sql.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public class Desktop extends Application {
    @FXML StackPane body;
    @FXML Button back, exit;
    @FXML Label message;
    long id;
    Store.Account user;
    Runnable refresh = () -> {};
    final Deque<Map<String,Integer>> history = new ArrayDeque<>();
    final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(2), e -> tick()));

    @Override public void start(Stage stage) throws Exception {
        var loader = new FXMLLoader(getClass().getResource("/desktop.fxml"));
        loader.setController(this);
        stage.setScene(new Scene(loader.load(), 920, 680));
        stage.setTitle("Курс • Инвестиционная площадка");
        stage.setMinWidth(760);
        stage.setMinHeight(650);
        stage.show();
        Store.rates.put("USD",9000);
        Store.rates.put("EUR",9900);
        Store.rates.put("CNY",1250);
        Store.rates.put("GBP",11500);
        history.add(Store.quotes());
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();
        Store.configure();
        database();
    }

    void tick() {
        Store.tick();
        history.add(Store.quotes());
        if (history.size()>60) history.removeFirst();
        refresh.run();
    }

    void status(String text,boolean error) {
        message.setStyle("-fx-padding:4 32 16 32; -fx-text-fill:"+(error?"#ad2847":"#076352"));
        message.setText(text);
    }

    <T> void run(Callable<T> action,Consumer<T> success) {
        body.getScene().getRoot().setDisable(true);
        status("Подождите…",false);
        Thread.startVirtualThread(() -> {
            try {
                T result=action.call();
                Platform.runLater(() -> {
                    body.getScene().getRoot().setDisable(false);
                    status("",false);
                    success.accept(result);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    body.getScene().getRoot().setDisable(false);
                    String text=e instanceof IllegalArgumentException ? e.getMessage()
                        : e instanceof SQLIntegrityConstraintViolationException ? "Почта уже занята"
                        : "Проверьте MySQL Server, имя пользователя, пароль и права доступа.";
                    status(text,true);
                });
            }
        });
    }

    Button button(String text,Runnable action) {
        var b=new Button(text);
        b.setOnAction(e -> action.run());
        return b;
    }

    Button primary(String text,Runnable action) {
        var b=button(text,action);
        b.getStyleClass().add("primary");
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    void page(String title,int width,Node... nodes) {
        refresh=() -> {};
        status("",false);
        exit.setVisible(user!=null);
        back.setVisible(user!=null && !title.equals("Главное меню"));
        var heading=new Label(title);
        heading.getStyleClass().add("title");
        var card=new VBox(12,heading);
        card.getStyleClass().add("card");
        card.setMaxWidth(width);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.getChildren().addAll(nodes);
        body.getChildren().setAll(card);
    }

    void database() {
        var name=new TextField(Store.dbUser);
        var pass=new PasswordField();
        pass.setPromptText("Пароль MySQL");
        if(Store.password!=null) pass.setText(Store.password);
        var connect=primary("Подключиться",() -> {
            Store.dbUser=name.getText().strip();
            Store.password=pass.getText();
            run(() -> { Store.initialize(); return true; }, ok -> login());
        });
        pass.setOnAction(e -> connect.fire());
        page("Подключение к MySQL",420,new Label("Пользователь базы данных"),name,pass,connect);
        if(Store.password!=null) connect.fire();
        else pass.requestFocus();
    }

    @FXML void login() {
        user=null;
        id=0;
        var email=new TextField("demo@example.com");
        var pass=new PasswordField();
        var enter=primary("Войти",() -> {
            String address=email.getText().strip(), secret=pass.getText();
            run(() -> {
                long account=Store.login(address,secret);
                var state=Store.state(account);
                return Map.entry(account,state);
            }, result -> { id=result.getKey(); user=result.getValue(); menu(); });
        });
        pass.setOnAction(e -> enter.fire());
        page("Вход в приложение",420,new Label("Почта"),email,new Label("Пароль"),pass,enter,
            new Label("Демосчёт   •   Invest2026"));
        pass.requestFocus();
    }

    String rub(long n) { return String.format(Locale.forLanguageTag("ru-RU"),"%,.2f ₽",n/100.0); }

    long total() {
        long sum=user.cash();
        for(var item:user.amounts().entrySet()) sum+=item.getValue()*Store.rates.get(item.getKey());
        return sum;
    }

    @FXML void menu() {
        var balance=new Label();
        balance.getStyleClass().add("balance");
        balance.setMaxWidth(Double.MAX_VALUE);
        var nav=new HBox(12,button("Аккаунт",this::profile),button("Финансы",this::finance),
            primary("График и сделки",this::market));
        for(Node n:nav.getChildren()) {
            HBox.setHgrow(n,Priority.ALWAYS);
            ((Button)n).setMaxSize(Double.MAX_VALUE,100);
            ((Button)n).setPrefHeight(78);
        }
        page("Главное меню",720,new Label(user.name()),balance,
            new Label("Доступно для покупок   "+rub(user.cash())),nav);
        refresh=() -> balance.setText("Стоимость портфеля    "+rub(total()));
        refresh.run();
    }

    void profile() {
        var name=new TextField(user.name());
        var phone=new TextField(user.phone());
        var mail=new TextField(user.email());
        var pass=new PasswordField();
        pass.setPromptText("Оставьте пустым для сохранения пароля");
        page("Аккаунт",480,new Label("ФИО"),name,new Label("Телефон"),phone,
            new Label("Почта"),mail,new Label("Новый пароль"),pass,primary("Сохранить",() -> {
                var in=new Store.Input(mail.getText().strip(),pass.getText(),name.getText().strip(),phone.getText(),null,0,0);
                run(() -> { Store.profile(id,in); return Store.state(id); },
                    result -> { user=result; menu(); status("Данные сохранены",false); });
            }));
    }

    TableView<String[]> table(String... headers) {
        var t=new TableView<String[]>();
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setFixedCellSize(27);
        t.setPrefHeight(152);
        t.setPlaceholder(new Label("Нет остатков"));
        for(int i=0;i<headers.length;i++) {
            int index=i;
            var col=new TableColumn<String[],String>(headers[i]);
            col.setCellValueFactory(row -> new SimpleStringProperty(row.getValue()[index]));
            col.setSortable(false);
            t.getColumns().add(col);
        }
        return t;
    }

    void finance() {
        var t=table("Валюта","Количество","Стоимость");
        t.setPrefHeight(185);
        var sum=new Label();
        page("Финансы",700,t,sum);
        refresh=() -> {
            t.getItems().clear();
            if(user.cash()>0) t.getItems().add(new String[]{"RUB",rub(user.cash()),rub(user.cash())});
            user.amounts().forEach((key,n) -> t.getItems().add(new String[]{key,n.toString(),rub(n*Store.rates.get(key))}));
            sum.setText("Всего   "+rub(total()));
        };
        refresh.run();
    }

    void market() {
        var choice=new ComboBox<String>();
        choice.getItems().addAll(Store.rates.keySet());
        choice.getSelectionModel().selectFirst();
        var y=new NumberAxis();
        y.setForceZeroInRange(false);
        var x=new NumberAxis(-118,0,20);
        x.setLabel("Секунды до текущего момента");
        var chart=new LineChart<Number,Number>(x,y);
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setCreateSymbols(false);
        chart.setPrefHeight(185);
        chart.setMinHeight(110);
        var series=new XYChart.Series<Number,Number>();
        chart.getData().add(series);
        var t=table("Валюта","Курс","Изменение за 2 с");
        var quantity=new TextField("1");
        quantity.setPrefWidth(85);
        var info=new Label();
        var cost=new Label();
        var buy=primary("Купить",() -> deal(choice.getValue(),quantity.getText(),1));
        var sell=button("Продать",() -> deal(choice.getValue(),quantity.getText(),-1));
        sell.getStyleClass().add("sell");
        var controls=new HBox(12,new Label("Количество"),quantity,buy,sell,cost);
        controls.setAlignment(Pos.CENTER_LEFT);
        var header=new HBox(16,choice,info);
        header.setAlignment(Pos.CENTER_LEFT);
        page("График и сделки",860,header,chart,t,controls);
        refresh=() -> {
            String c=choice.getValue();
            info.setText(rub(Store.rates.get(c))+"    •    В наличии "+user.amounts().getOrDefault(c,0L)
                +" "+c+"    •    Свободно "+rub(user.cash()));
            int time=2-2*history.size();
            series.getData().clear();
            for(var point:history) {
                series.getData().add(new XYChart.Data<>(time,point.get(c)/100.0));
                time+=2;
            }
            x.setLowerBound(Math.min(-10,2-2*history.size()));
            x.setTickUnit(history.size()>15?20:4);
            var it=history.descendingIterator();
            var latest=it.next();
            var prev=it.hasNext()?it.next():latest;
            t.getItems().clear();
            latest.forEach((key,value) -> {
                int diff=value-prev.get(key);
                t.getItems().add(new String[]{key,rub(value),(diff>0?"+":"")+rub(diff)});
            });
            try { cost.setText(rub((long)Integer.parseInt(quantity.getText())*Store.rates.get(c))); }
            catch(NumberFormatException e) { cost.setText("—"); }
        };
        choice.setOnAction(e -> refresh.run());
        quantity.textProperty().addListener((o,a,b) -> refresh.run());
        refresh.run();
    }

    void deal(String currency,String text,int sign) {
        int n;
        try { n=Integer.parseInt(text); }
        catch(NumberFormatException e) { n=0; }
        if(n<1 || n>1000000) { status("Введите целое число от 1 до 1 000 000",true); return; }
        var input=new Store.Input(null,null,null,null,currency,n*sign,Store.rates.get(currency));
        run(() -> {
            try(var db=Store.connect()) { Store.trade(db,id,input); }
            return Store.state(id);
        }, result -> {
            user=result;
            refresh.run();
            status("Сделка выполнена по курсу "+rub(input.price()),false);
        });
    }
}
