package by.gdev.navigationfx.demo;

import by.gdev.navigationfx.navigation.NavEntry;
import by.gdev.navigationfx.navigation.NavHost;
import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

import java.util.stream.Collectors;

/**
 * Один уровень навигации примера: список истории, {@link NavHost} для него и строка состояния.
 * <p>История ({@link ObservableList}) создаётся здесь и остаётся у приложения: переходы делаются
 * обычными методами списка — {@code addLast} открывает экран, {@code removeLast} возвращает назад.
 * Отдельного контроллера навигации в разделе нет.
 * <p>Правила экранов передаются списком {@link NavEntry} в конструктор {@code NavHost}. Общий
 * {@code sealed}-предок {@link SectionRoute} даёт проверку полноты: забытое правило видно при создании
 * раздела, а не при нажатии кнопки.
 * <p>Строка состояния — сосед {@code NavHost} в этом {@link BorderPane}, а не его дочерний узел:
 * {@code getChildren()} контейнера принадлежит библиотеке и пересобирается при каждой смене верхнего
 * маршрута.
 */
final class Section extends BorderPane {

    /** Отступ между элементами экрана. */
    private static final double GAP = 10;

    /** Название раздела для строки состояния. */
    private final String name;

    /** История переходов раздела: первый элемент — стартовый экран, последний — показанный. */
    private final ObservableList<SectionRoute> history =
            FXCollections.observableArrayList(new SectionRoute.Home());

    /** Строка состояния: длина истории и её содержимое после каждого перехода. */
    private final Label status = new Label();

    /** Сколько раз в этом разделе собран экран с отключённым кэшем; номер показан на самом экране. */
    private int uncachedBuilds;

    /**
     * Создаёт раздел: регистрирует правила всех трёх экранов, подписывается на историю и показывает
     * её последний элемент.
     *
     * @param name название раздела, выводится в строке состояния
     */
    Section(String name) {
        this.name = name;

        NavHost<SectionRoute> host = new NavHost<>(
                history,
                new NavEntry<SectionRoute.Home>(route -> homeScreen()) { },
                new NavEntry<SectionRoute.Details>(route -> detailsScreen(route.text(), route.depth())) { },
                new NavEntry<SectionRoute.Uncached>(false, route -> uncachedScreen()) { }
        );

        setCenter(host);
        setBottom(status);

        history.addListener((InvalidationListener) _ -> updateStatus());
        updateStatus();
    }

    /**
     * Стартовый экран: поле для параметра перехода и две кнопки входа вглубь.
     *
     * <p>Текст поля читается в момент нажатия и попадает в маршрут — экран о переходе ничего не знает.
     */
    private VBox homeScreen() {
        TextField parameter = new TextField();
        parameter.setPromptText("Параметр для экрана Details");

        Button openDetails = new Button("Открыть Details");
        openDetails.setOnAction(_ -> history.addLast(new SectionRoute.Details(parameter.getText(), 1)));

        Button openUncached = new Button("Открыть экран без кэша");
        openUncached.setOnAction(_ -> history.addLast(new SectionRoute.Uncached()));

        return new VBox(GAP,
                new Label(name + ": стартовый экран"),
                parameter,
                openDetails,
                openUncached
        );
    }

    /**
     * Экран с параметром и включённым кэшем.
     *
     * <p>Введённый в поле текст сохраняется, пока этот экземпляр маршрута лежит в истории: возврат с
     * более глубокого экрана показывает тот же узел {@link TextField}.
     *
     * @param text  параметр, переданный при переходе
     * @param depth порядковый номер шага в истории
     */
    private VBox detailsScreen(String text, int depth) {
        TextField state = new TextField();
        state.setPromptText("Введите текст — он останется здесь после возврата назад");

        Button next = new Button("Открыть следующий Details");
        next.setOnAction(_ -> history.addLast(new SectionRoute.Details(text, depth + 1)));

        Button back = new Button("Назад");
        back.setOnAction(_ -> history.removeLast());

        return new VBox(GAP,
                new Label("Details, шаг " + depth + ", параметр: " + text),
                state,
                next,
                back
        );
    }

    /**
     * Экран с отключённым кэшем: регистрируется как {@code new NavEntry<…>(false, …) { }}, поэтому
     * номер сборки в тексте увеличивается при каждом показе.
     */
    private VBox uncachedScreen() {
        int build = ++uncachedBuilds;

        Button back = new Button("Назад");
        back.setOnAction(_ -> history.removeLast());

        return new VBox(GAP,
                new Label("Экран без кэша: сборка №" + build),
                new Label("Кэш отключён вторым аргументом NavEntry, поэтому узел создаётся заново при каждом показе."),
                back
        );
    }

    /**
     * Перерисовывает строку состояния: показывает длину истории и её содержимое от старта к текущему
     * экрану.
     */
    private void updateStatus() {
        String trail = history.stream()
                .map(Section::describe)
                .collect(Collectors.joining(" → "));
        status.setText(name + ", экранов в истории: " + history.size() + ": " + trail);
    }

    /**
     * Короткая подпись маршрута для строки состояния.
     *
     * @param route маршрут из истории
     * @return имя экрана и его параметр, отличающий шаги друг от друга
     */
    private static String describe(SectionRoute route) {
        return switch (route) {
            case SectionRoute.Home() -> "Home";
            case SectionRoute.Details details -> "Details " + details.depth();
            case SectionRoute.Uncached() -> "Uncached";
        };
    }
}
