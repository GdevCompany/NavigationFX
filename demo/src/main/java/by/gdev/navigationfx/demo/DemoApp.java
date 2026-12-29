package by.gdev.navigationfx.demo;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;

/**
 * Класс приложения примера: окно с панелью вкладок, на каждой вкладке — свой {@link Section}.
 *
 * <p>Оба раздела создаются при старте, и у каждого свой список истории и свой
 * {@link by.gdev.navigationfx.navigation.NavHost}. Переключение вкладки историю не меняет: раздел
 * возвращается на тот экран, на котором его оставили.
 *
 * <p>Пакет открыт модулю {@code javafx.graphics} в {@code module-info.java}: класс приложения
 * создаётся рефлективно.
 */
public final class DemoApp extends Application {

    /**
     * Создаёт класс приложения без предварительной работы: JavaFX вызывает этот конструктор рефлективно
     * перед {@link #start(Stage)}.
     */
    public DemoApp() {
    }

    /**
     * Собирает окно: панель вкладок без возможности закрыть вкладку и по одному разделу на вкладку.
     *
     * @param stage окно, созданное JavaFX перед показом
     */
    @Override
    public void start(Stage stage) {
        TabPane tabs = new TabPane(
                new Tab("Раздел 1", new Section("Раздел 1")),
                new Tab("Раздел 2", new Section("Раздел 2"))
        );
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        stage.setTitle("NavigationFX: пример навигации");
        stage.setScene(new Scene(tabs, 640, 420));
        stage.show();
    }

    /**
     * Точка входа для запуска из среды разработки.
     *
     * @param args аргументы командной строки, передаются в {@code Application.launch} без изменений
     */
    public static void main(String[] args) {
        launch(args);
    }
}
