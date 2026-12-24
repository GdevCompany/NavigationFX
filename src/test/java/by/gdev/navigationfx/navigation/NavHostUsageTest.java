package by.gdev.navigationfx.navigation;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Как пользоваться рендерером: история как список приложения, открытие и закрытие
 * экрана мутацией списка, узел на экземпляр маршрута, сохранение состояния экрана,
 * независимость двух уровней, отписка и ошибки сборки графа.
 *
 * <p>Правило, которое проверяет каждый тест, названо в его комментарии.
 */
class NavHostUsageTest {

    /** Маршруты уровня: экран без данных и экран с данными. */
    sealed interface MainRoute extends NavRoute {

        /** Экран без данных. */
        record Plain() implements MainRoute { }

        /** Экран с данными. */
        record Greeting(String name) implements MainRoute { }

        /** Тяжёлый экран: его запись объявлена без кэша. */
        record Heavy() implements MainRoute { }
    }

    /**
     * Маршрут вне {@code sealed}-иерархии уровня: его список принимает, а записей для
     * него нет.
     */
    record ForeignRoute() implements NavRoute { }

    /** Второй маршрут вне иерархии — нужен, чтобы показать несвязанность типов. */
    record OtherRoute() implements NavRoute { }

    /** Уровень, в котором один экран не внесён в реестр. */
    sealed interface PartialRoute extends NavRoute {

        /** Экран с записью. */
        record One() implements PartialRoute { }

        /** Экран без записи — про него и должен сообщить fail-fast. */
        record Forgotten() implements PartialRoute { }
    }

    /** Экран без данных. */
    static class PlainScreen extends StackPane { }

    /** Экран с данными: данные приходят в конструктор из маршрута. */
    static class GreetingScreen extends StackPane {

        final String name;

        GreetingScreen(String name) {
            this.name = name;
        }
    }

    private ObservableList<MainRoute> backStack;
    private final List<GreetingScreen> createdGreetingScreens = new ArrayList<>();
    private final List<StackPane> createdHeavyScreens = new ArrayList<>();

    @BeforeEach
    void setUp() {
        backStack = FXCollections.observableArrayList(new MainRoute.Plain());
    }

    /**
     * Записи уровня; фабрики запоминают каждый созданный узел, а {@link MainRoute.Heavy}
     * объявлен без кэша.
     */
    @SuppressWarnings("unchecked")
    private NavEntry<? extends MainRoute>[] entries() {
        return new NavEntry[]{
                new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { },
                new NavEntry<MainRoute.Greeting>(route -> {
                    GreetingScreen screen = new GreetingScreen(route.name());
                    createdGreetingScreens.add(screen);
                    return screen;
                }) { },
                new NavEntry<MainRoute.Heavy>(false, route -> {
                    StackPane screen = new StackPane();
                    createdHeavyScreens.add(screen);
                    return screen;
                }) { }
        };
    }

    /** Узел, показанный сейчас — рендерер держит в children единственный узел. */
    private static Node shownNode(NavHost<?> host) {
        return host.getChildren().get(0);
    }

    @Test
    void constructorShowsTheLastRouteOfTheHistory() {
        // Правило: показанный экран — последний элемент списка на момент сборки;
        // рендерер рисует его сразу, ещё без окна Scene.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        assertEquals(1, host.getChildren().size());
        assertSame(PlainScreen.class, shownNode(host).getClass());
        assertTrue(createdGreetingScreens.isEmpty());
    }

    @Test
    void addLastOpensANewScreenBuiltFromTheRoute() {
        // Правило: открытие экрана — это addLast в список приложения; данные входят
        // в конструктор узла из маршрута.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertEquals(1, createdGreetingScreens.size());
        assertEquals("Ann", createdGreetingScreens.get(0).name);
        assertSame(createdGreetingScreens.get(0), shownNode(host));
    }

    @Test
    void removeLastClosesTheScreenAndShowsThePreviousOne() {
        // Правило: закрытие экрана — removeLast; показывается предыдущий маршрут
        // истории со своим узлом.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        backStack.addLast(new MainRoute.Greeting("Ann"));

        backStack.removeLast();

        assertSame(PlainScreen.class, shownNode(host).getClass());
    }

    @Test
    void nodeSurvivesWhileItsRouteStaysInHistory() {
        // Правило: узел живёт, пока его маршрут лежит в истории, — возврат назад
        // показывает тот же экран с тем же состоянием, а не новый.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        MainRoute.Greeting greeting = new MainRoute.Greeting("Ann");
        backStack.addLast(greeting);
        Node opened = shownNode(host);
        opened.setUserData("введённое поле");

        backStack.addLast(new MainRoute.Plain());
        backStack.removeLast();

        assertSame(opened, shownNode(host));
        assertEquals("введённое поле", shownNode(host).getUserData());
    }

    @Test
    void twoEqualRoutesAreTwoScreens() {
        // Правило: идентичность визита — это экземпляр маршрута. Два равных по
        // значениям объекта дают два узла с двумя состояниями.
        new NavHost<>(backStack, entries());
        backStack.addLast(new MainRoute.Greeting("Ann"));
        backStack.addLast(new MainRoute.Plain());
        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertEquals(2, createdGreetingScreens.size());
    }

    @Test
    void sameRouteInstanceTwiceSharesOneNode() {
        // Правило (ловушка): один и тот же объект в двух позициях истории — один и тот
        // же узел. Экран уровня открывают новым экземпляром маршрута.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        MainRoute.Greeting shared = new MainRoute.Greeting("Ann");
        backStack.addLast(shared);
        Node first = shownNode(host);
        backStack.addLast(new MainRoute.Plain());
        backStack.addLast(shared);

        assertEquals(1, createdGreetingScreens.size());
        assertSame(first, shownNode(host));
    }

    @Test
    void emptyHistoryShowsNothing() {
        // Правило: пустая история — пустой контейнер; список может опустеть, и это не
        // ошибка, а состояние «экрана нет».
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        backStack.clear();

        assertTrue(host.getChildren().isEmpty());
    }

    @Test
    void hostDoesNotTouchScreenVisibility() {
        // Правило: рендерер распоряжается составом children, а не visible/managed
        // показанного узла — экран свободен управлять своей видимостью.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        Node plainNode = shownNode(host);
        plainNode.setVisible(false);
        plainNode.setManaged(false);

        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertFalse(plainNode.isVisible());
        assertFalse(plainNode.isManaged());
        assertEquals(1, host.getChildren().size());
    }

    @Test
    void disposeStopsRendering() {
        // Правило: отписавшись от истории, рендерер больше не реагирует на её мутации;
        // сам список при этом живёт своей жизнью.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        host.dispose();
        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertTrue(createdGreetingScreens.isEmpty());
        assertEquals(1, host.getChildren().size());
    }

    @Test
    void twoLevelsKeepTheirOwnHistory() {
        // Правило: сколько списков, столько уровней — мутация одного не трогает другой.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        ObservableList<MainRoute> secondBackStack =
                FXCollections.observableArrayList(new MainRoute.Greeting("Bob"));
        NavHost<MainRoute> secondHost = new NavHost<>(secondBackStack, entries());

        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertEquals(1, secondHost.getChildren().size());
        assertEquals("Bob", ((GreetingScreen) shownNode(secondHost)).name);
        assertEquals("Ann", ((GreetingScreen) shownNode(host)).name);
    }

    @Test
    void graphAssemblyErrorsFailLoudly() {
        // Правило: каждая ошибка сборки графа — своё исключение, а не молчаливое
        // поведение.
        // Маршрут в истории без записи реестра.
        ObservableList<NavRoute> history = FXCollections.observableArrayList(new ForeignRoute());
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(history, new NavEntry<OtherRoute>(route -> new StackPane()) { })
        );
        // Дубликат записи на один класс маршрута.
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(
                        backStack,
                        new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { },
                        new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { }
                )
        );
        // Null-запись в реестре.
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(backStack, null, null)
        );
        // Null-маршрут в истории.
        ObservableList<MainRoute> historyWithNull = FXCollections.observableArrayList();
        historyWithNull.add(null);
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(historyWithNull, entries())
        );
    }

    @Test
    void sealedLevelWithAForgottenScreenFailsAtAssembly() {
        // Правило: список экранов sealed-уровня известен заранее, поэтому отсутствие
        // записи для одного из них — IllegalStateException при сборке графа, а не
        // первый клик пользователя.
        assertThrows(
                IllegalStateException.class,
                () -> new NavHost<>(
                        FXCollections.observableArrayList(new PartialRoute.One()),
                        new NavEntry<PartialRoute.One>(route -> new StackPane()) { }
                )
        );

        // Тот же уровень, но с полной росписью, собирается — проверка не мешает.
        NavHost<PartialRoute> completeHost = new NavHost<>(
                FXCollections.observableArrayList(new PartialRoute.One()),
                new NavEntry<PartialRoute.One>(route -> new StackPane()) { },
                new NavEntry<PartialRoute.Forgotten>(route -> new StackPane()) { }
        );

        assertEquals(1, completeHost.getChildren().size());
    }

    @Test
    void screenIsDroppedWhenItsRouteLeavesHistory() {
        // Правило: кэш узла живёт ровно столько, сколько его маршрут лежит в истории.
        // Закрыли экран — следующим входом собирается новый, состояние сброшено.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        MainRoute.Greeting greeting = new MainRoute.Greeting("Ann");
        backStack.addLast(greeting);
        Node opened = shownNode(host);
        opened.setUserData("введённое поле");

        backStack.removeLast();
        backStack.addLast(greeting);

        assertEquals(2, createdGreetingScreens.size());
        assertNotSame(opened, shownNode(host));
    }

    @Test
    void uncacheableScreenIsRebuiltOnEveryShow() {
        // Правило: запись без кэша пересобирает узел на каждый показ — экран не
        // занимает память, находясь в глубине истории.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        MainRoute.Heavy heavy = new MainRoute.Heavy();
        backStack.addLast(heavy);
        Node first = shownNode(host);

        backStack.addLast(new MainRoute.Plain());
        backStack.addLast(heavy);

        assertEquals(2, createdHeavyScreens.size());
        assertNotSame(first, shownNode(host));
    }

    @Test
    void mutationBelowTheTopDoesNotRebuildTheShownScreen() {
        // Правило: меняется только показанный экран — мутация середины истории не
        // пересобирает узел, даже если его запись объявлена без кэша.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        backStack.addLast(new MainRoute.Greeting("Ann"));
        MainRoute.Heavy heavy = new MainRoute.Heavy();
        backStack.addLast(heavy);
        Node shown = shownNode(host);

        backStack.remove(0);
        backStack.remove(0);

        assertSame(shown, shownNode(host));
        assertEquals(1, createdHeavyScreens.size());
    }
}
