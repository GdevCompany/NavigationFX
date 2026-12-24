package by.gdev.navigationfx.navigation;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты основных сценариев работы {@link NavHost}: управление историей через список приложения,
 * создание узла на каждый экземпляр маршрута, сохранение состояния при возврате назад,
 * независимость нескольких уровней навигации, освобождение ресурсов и проверка ошибок при старте.
 *
 * <p>Проверяемое правило указано в комментарии внутри каждого теста.
 */
class NavHostUsageTest {

    /** Маршруты основного уровня: экран без данных, экран с данными и экран без кэширования. */
    sealed interface MainRoute extends NavRoute {

        /** Экран без параметров. */
        record Plain() implements MainRoute { }

        /** Экран с именем пользователя. */
        record Greeting(String name) implements MainRoute { }

        /** Тяжёлый экран, для которого отключено кэширование узла. */
        record Heavy() implements MainRoute { }
    }

    /** Маршрут вне {@code sealed}-иерархии основного уровня, не зарегистрированный в реестре. */
    record ForeignRoute() implements NavRoute { }

    /** Второй независимый маршрут вне иерархии для проверки несовпадающих записей. */
    record OtherRoute() implements NavRoute { }

    /** Тестовый {@code sealed}-уровень, в котором один экран забыли зарегистрировать. */
    sealed interface PartialRoute extends NavRoute {

        /** Зарегистрированный экран. */
        record One() implements PartialRoute { }

        /** Незарегистрированный экран, который должна поймать проверка при старте. */
        record Forgotten() implements PartialRoute { }
    }

    /** Экран без параметров. */
    static class PlainScreen extends StackPane { }

    /** Экран с параметрами, переданными из маршрута в конструктор. */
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
     * Записи реестра уровня: фабрики сохраняют все созданные экраны в списки для проверок,
     * а для {@link MainRoute.Heavy} кэширование отключено ({@code cacheable = false}).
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

    /** Возвращает единственный активный узел из {@code getChildren()} самого {@code NavHost}. */
    private static Node shownNode(NavHost<?> host) {
        return host.getChildren().get(0);
    }

    @Test
    void constructorShowsTheLastRouteOfTheHistory() {
        // Правило: сразу после создания NavHost отображает последний маршрут из списка,
        // даже если сам контейнер ещё не добавлен в окно (Scene).
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        assertEquals(1, host.getChildren().size());
        assertSame(PlainScreen.class, shownNode(host).getClass());
        assertTrue(createdGreetingScreens.isEmpty());
    }

    @Test
    void addLastOpensANewScreenBuiltFromTheRoute() {
        // Правило: вызов addLast() открывает новый экран и передаёт ему параметры из маршрута.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertEquals(1, createdGreetingScreens.size());
        assertEquals("Ann", createdGreetingScreens.get(0).name);
        assertSame(createdGreetingScreens.get(0), shownNode(host));
    }

    @Test
    void removeLastClosesTheScreenAndShowsThePreviousOne() {
        // Правило: вызов removeLast() закрывает текущий экран и возвращает предыдущий из истории.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        backStack.addLast(new MainRoute.Greeting("Ann"));

        backStack.removeLast();

        assertSame(PlainScreen.class, shownNode(host).getClass());
    }

    @Test
    void nodeSurvivesWhileItsRouteStaysInHistory() {
        // Правило: узел хранится в кэше, пока его маршрут остаётся в истории — при возврате
        // назад отображается тот же экран с сохранённым состоянием.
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
        // Правило: кэш привязан к ссылке на объект маршрута. Два разных экземпляра
        // с одинаковыми полями создают два независимых экрана.
        new NavHost<>(backStack, entries());
        backStack.addLast(new MainRoute.Greeting("Ann"));
        backStack.addLast(new MainRoute.Plain());
        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertEquals(2, createdGreetingScreens.size());
    }

    @Test
    void sameRouteInstanceTwiceSharesOneNode() {
        // Правило (частая ошибка): одна и та же ссылка на объект маршрута в двух местах истории
        // ссылается на один и тот же UI-узел. Для нового перехода создавайте новый экземпляр маршрута.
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
        // Правило: clear() убирает экран из getChildren(), забывает его узел в кэше
        // и позволяет открыть тот же маршрут заново новым экраном.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());
        MainRoute.Greeting greeting = new MainRoute.Greeting("Ann");
        backStack.addLast(greeting);
        Node beforeClear = shownNode(host);

        backStack.clear();

        assertTrue(host.getChildren().isEmpty());

        backStack.addLast(greeting);

        assertEquals(1, host.getChildren().size());
        assertEquals(2, createdGreetingScreens.size());
        assertNotSame(beforeClear, shownNode(host));
    }

    @Test
    void hostDoesNotTouchScreenVisibility() {
        // Правило: NavHost управляет только составом getChildren() и не трогает свойства
        // visible и managed у самих экранов.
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
        // Правило: после вызова dispose() NavHost отписывается от обновлений списка
        // и перестаёт реагировать на его изменения.
        NavHost<MainRoute> host = new NavHost<>(backStack, entries());

        host.dispose();
        backStack.addLast(new MainRoute.Greeting("Ann"));

        assertTrue(createdGreetingScreens.isEmpty());
        assertEquals(1, host.getChildren().size());
    }

    @Test
    void twoLevelsKeepTheirOwnHistory() {
        // Правило: независимые списки истории и их NavHost работают изолированно друг от друга.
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
        // Правило: ошибки конфигурации обнаруживаются сразу при создании NavHost.
        // 1. В стартовой истории есть маршрут, для которого не передан NavEntry.
        // Уровень открыт (sealed-предка нет), поэтому передаём sealedRoutesRequired = false —
        // иначе конструктор сначала потребовал бы sealed-иерархию.
        ObservableList<NavRoute> history = FXCollections.observableArrayList(new ForeignRoute());
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(false, history, new NavEntry<OtherRoute>(route -> new StackPane()) { })
        );
        // 2. Для одного класса маршрута передано больше одной записи NavEntry.
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(
                        backStack,
                        new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { },
                        new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { }
                )
        );
        // 3. В конструктор передана null-запись.
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(backStack, null, null)
        );
        // 4. В стартовом списке истории оказался null.
        ObservableList<MainRoute> historyWithNull = FXCollections.observableArrayList();
        historyWithNull.add(null);
        assertThrows(
                IllegalArgumentException.class,
                () -> new NavHost<>(historyWithNull, entries())
        );
    }

    @Test
    void sealedLevelWithAForgottenScreenFailsAtAssembly() {
        // Правило: если маршруты объединены в sealed interface, конструктор NavHost проверяет
        // все его реализации и выбрасывает IllegalStateException, если какой-то экран забыли.
        assertThrows(
                IllegalStateException.class,
                () -> new NavHost<>(
                        FXCollections.observableArrayList(new PartialRoute.One()),
                        new NavEntry<PartialRoute.One>(route -> new StackPane()) { }
                )
        );

        // Когда зарегистрированы все реализации sealed-интерфейса, NavHost создаётся без ошибки.
        NavHost<PartialRoute> completeHost = new NavHost<>(
                FXCollections.observableArrayList(new PartialRoute.One()),
                new NavEntry<PartialRoute.One>(route -> new StackPane()) { },
                new NavEntry<PartialRoute.Forgotten>(route -> new StackPane()) { }
        );

        assertEquals(1, completeHost.getChildren().size());
    }

    @Test
    void openRouteHierarchyNeedsAnExplicitOptOut() {
        // Правило: по умолчанию уровень обязан быть sealed-иерархией — без общего предка
        // полноту реестра проверить невозможно, поэтому открытая иерархия вызывает ошибку при старте.
        assertThrows(
                IllegalStateException.class,
                () -> new NavHost<>(
                        FXCollections.observableArrayList(new ForeignRoute()),
                        new NavEntry<ForeignRoute>(route -> new StackPane()) { }
                )
        );

        // Явный отказ от проверки через sealedRoutesRequired = false создаёт тот же уровень.
        NavHost<ForeignRoute> openHost = new NavHost<>(
                false,
                FXCollections.observableArrayList(new ForeignRoute()),
                new NavEntry<ForeignRoute>(route -> new StackPane()) { }
        );

        assertEquals(1, openHost.getChildren().size());
    }

    @Test
    void routeWithoutEntryFailsOnlyInLogAfterAssembly() {
        // Правило: после запуска ошибка «для маршрута нет записи» возникает внутри слушателя списка.
        // JavaFX выводит её в консоль ошибок (stderr), но не передаёт в вызывающий код:
        // addLast() завершается без исключения, история растёт, а показывается прежний экран.
        // Иерархия открыта (false), потому что sealed-иерархия такой ошибки не допускает.
        ObservableList<NavRoute> history = FXCollections.observableArrayList(new ForeignRoute());
        NavHost<NavRoute> host = new NavHost<>(
                false,
                history,
                new NavEntry<ForeignRoute>(route -> new PlainScreen()) { }
        );
        Node shown = shownNode(host);

        assertDoesNotThrow(() -> history.addLast(new OtherRoute()));

        assertEquals(2, history.size());
        assertSame(shown, shownNode(host));
    }

    @Test
    void nullAddedAfterAssemblyStaysSilentAndLeavesGetLastEmpty() {
        // Правило: если добавить null после запуска, исключение тоже не дойдёт до вызывающего кода.
        // Последним элементом истории при этом станет null — вызов backStack.getLast()
        // вернёт null вместо маршрута, а показываемый экран не изменится.
        ObservableList<NavRoute> history = FXCollections.observableArrayList(new ForeignRoute());
        NavHost<NavRoute> host = new NavHost<>(
                false,
                history,
                new NavEntry<ForeignRoute>(route -> new PlainScreen()) { }
        );
        Node shown = shownNode(host);

        assertDoesNotThrow(() -> history.addLast(null));

        assertNull(history.getLast());
        assertSame(shown, shownNode(host));
    }

    @Test
    void screenIsDroppedWhenItsRouteLeavesHistory() {
        // Правило: при удалении маршрута из истории его узел удаляется из кэша;
        // при повторном открытии создаётся новый экземпляр экрана.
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
        // Правило: запись с отключённым кэшем (cacheable = false) создаёт экран заново при каждом показе.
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
        // Правило: удаление элементов из начала или середины истории не пересобирает
        // текущий отображаемый экран, даже если для него отключено кэширование.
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
