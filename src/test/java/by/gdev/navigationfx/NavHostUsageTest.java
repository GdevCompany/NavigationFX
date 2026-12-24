package by.gdev.navigationfx;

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
 * Как пользоваться навигацией: сборка реестра по классам маршрутов, ленивое
 * создание узлов, переиспользование узла по значению маршрута, принадлежность
 * видимости хосту, шаг назад, независимость двух хостов, полнота sealed-уровня и
 * ошибки контракта.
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
    }

    /**
     * Маршрут вне {@code sealed}-иерархии уровня — чужой экран или забытый адрес:
     * записи для него нет, и проверить это можно только при переходе.
     */
    record UnregisteredRoute() implements NavRoute { }

    /** Уровень, в котором один экран не внесён в реестр. */
    sealed interface PartialRoute extends NavRoute {

        /** Экран с записью. */
        record One() implements PartialRoute { }

        /** Экран без записи — про него и должен сообщить fail-fast. */
        record Forgotten() implements PartialRoute { }
    }

    /** Экран без данных — один узел на единственное значение маршрута. */
    static class PlainScreen extends StackPane { }

    /** Экран с данными: данные приходят в конструктор из маршрута. */
    static class GreetingScreen extends StackPane {

        final String name;

        GreetingScreen(String name) {
            this.name = name;
        }
    }

    private NavHost host;
    private NavController controller;
    private final PlainScreen plainScreen = new PlainScreen();
    private final List<GreetingScreen> createdGreetingScreens = new ArrayList<>();

    @BeforeEach
    void setUp() {
        controller = new NavController();
    }

    /** Реестр: фабрика экрана с данными запоминает каждый созданный узел. */
    private NavEntry<?>[] entries() {
        return new NavEntry<?>[]{
                new NavEntry<MainRoute.Plain>(route -> plainScreen) { },
                new NavEntry<MainRoute.Greeting>(route -> {
                    GreetingScreen screen = new GreetingScreen(route.name());
                    createdGreetingScreens.add(screen);
                    return screen;
                }) { }
        };
    }

    /**
     * Узел, показанный сейчас.
     *
     * <p>Видимый узел в контейнере ровно один — это и есть правило о принадлежности
     * видимости хосту.
     */
    private Node shownNode() {
        return host.getChildren().stream()
                .filter(Node::isVisible)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void createOpensTheStartRouteAndBuildsItsNode() {
        // Правило: create(startRoute, controller, entries...) открывает названный
        // маршрут сразу — его узел создан, видим и управляем.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());

        assertEquals(new MainRoute.Plain(), controller.getCurrentRoute());
        assertEquals(1, host.getChildren().size());
        assertSame(plainScreen, shownNode());
        assertTrue(plainScreen.isManaged());
    }

    @Test
    void startRouteDataReachesTheScreenThroughItsFactory() {
        // Правило: данные маршрута входят в экран через его фабрику при первом же
        // показе — отдельного метода доставки нет.
        host = NavHost.create(new MainRoute.Greeting("Ann"), controller, entries());

        assertEquals(1, createdGreetingScreens.size());
        assertEquals("Ann", createdGreetingScreens.get(0).name);
        assertSame(createdGreetingScreens.get(0), shownNode());
    }

    @Test
    void nodeIsCreatedLazilyOnFirstNavigate() {
        // Правило: узел маршрута не существует до первого входа на него.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());
        assertTrue(createdGreetingScreens.isEmpty());

        controller.navigateTo(new MainRoute.Greeting("Ann"));

        assertEquals(1, createdGreetingScreens.size());
        assertSame(createdGreetingScreens.get(0), shownNode());
    }

    @Test
    void hostOwnsVisibilityOfTheShownNode() {
        // Правило: visible/managed показанного узла принадлежат хосту — предыдущий
        // узел скрывается, но из контейнера не удаляется.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());

        controller.navigateTo(new MainRoute.Greeting("Ann"));

        assertFalse(plainScreen.isVisible());
        assertFalse(plainScreen.isManaged());
        assertTrue(host.getChildren().contains(plainScreen));
        assertSame(createdGreetingScreens.get(0), shownNode());
    }

    @Test
    void oneNodePerRouteValueAndFreshNodeForAnotherValue() {
        // Правило: узел один на значение маршрута. Повторный вход с равными данными
        // переиспользует узел, вход с другими данными создаёт второй — данные больше
        // не приезжают в чужой узел.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());
        controller.navigateTo(new MainRoute.Greeting("Ann"));
        controller.navigateTo(new MainRoute.Plain());
        controller.navigateTo(new MainRoute.Greeting("Ann"));

        assertEquals(1, createdGreetingScreens.size());
        assertSame(createdGreetingScreens.get(0), shownNode());

        controller.navigateTo(new MainRoute.Greeting("Bob"));

        assertEquals(2, createdGreetingScreens.size());
        assertNotSame(createdGreetingScreens.get(0), shownNode());
        assertEquals("Bob", createdGreetingScreens.get(1).name);
        assertEquals(3, host.getChildren().size());
    }

    @Test
    void navigateBackShowsThePreviousRoute() {
        // Правило: «назад» показывает предыдущий маршрут и прячет текущий.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());
        controller.navigateTo(new MainRoute.Greeting("Ann"));

        controller.navigateBack();

        assertEquals(new MainRoute.Plain(), controller.getCurrentRoute());
        assertSame(plainScreen, shownNode());
        assertFalse(createdGreetingScreens.get(0).isVisible());
    }

    @Test
    void navigateBackOnTheStartRouteChangesNothing() {
        // Правило: на стартовом маршруте отступать некуда — «назад» ничего не меняет.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());

        controller.navigateBack();

        assertEquals(new MainRoute.Plain(), controller.getCurrentRoute());
        assertSame(plainScreen, shownNode());
    }

    @Test
    void twoHostsKeepIndependentHistories() {
        // Правило: у каждого хоста своя история и свои узлы — «назад» одного не
        // трогает другой.
        NavController secondController = new NavController();
        host = NavHost.create(new MainRoute.Plain(), controller, entries());
        NavHost secondHost = NavHost.create(
                new MainRoute.Greeting("Bob"),
                secondController,
                new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { },
                new NavEntry<MainRoute.Greeting>(route -> new GreetingScreen(route.name())) { }
        );
        controller.navigateTo(new MainRoute.Greeting("Ann"));

        controller.navigateBack();

        assertEquals(new MainRoute.Plain(), controller.getCurrentRoute());
        assertSame(plainScreen, shownNode());
        assertEquals(new MainRoute.Greeting("Bob"), secondController.getCurrentRoute());
        assertEquals(1, secondHost.getChildren().size());
        assertEquals(1, createdGreetingScreens.size());
    }

    @Test
    void contractViolationsFailLoudly() {
        // Правило: каждое нарушение контракта — IllegalArgumentException, а не
        // молчаливое поведение.
        host = NavHost.create(new MainRoute.Plain(), controller, entries());

        // Переход на маршрут, для которого в реестре нет записи (вне sealed-иерархии
        // уровня — проверить это можно только при переходе).
        assertThrows(
                IllegalArgumentException.class,
                () -> controller.navigateTo(new UnregisteredRoute())
        );
        // Стартовый маршрут без записи реестра — открывать нечего.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(new MainRoute.Greeting("Ann"), new NavController())
        );
        // Дубликат записи на один класс маршрута.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(
                        new MainRoute.Plain(),
                        new NavController(),
                        new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { },
                        new NavEntry<MainRoute.Plain>(route -> new PlainScreen()) { }
                )
        );
        // Null-запись в реестре.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(
                        new MainRoute.Plain(),
                        new NavController(),
                        new NavEntry<MainRoute.Plain>(route -> plainScreen) { },
                        null
                )
        );
    }

    @Test
    void sealedLevelWithAForgottenScreenFailsAtAssembly() {
        // Правило: список экранов sealed-уровня известен заранее, поэтому отсутствие
        // записи для одного из них — IllegalStateException при сборке графа, а не
        // первый клик пользователя.
        assertThrows(
                IllegalStateException.class,
                () -> NavHost.create(
                        new PartialRoute.One(),
                        new NavController(),
                        new NavEntry<PartialRoute.One>(route -> new StackPane()) { }
                )
        );

        // Тот же уровень, но с полной росписью, собирается — проверка не мешает.
        NavController sealedController = new NavController();
        host = NavHost.create(
                new PartialRoute.One(),
                sealedController,
                new NavEntry<PartialRoute.One>(route -> new StackPane()) { },
                new NavEntry<PartialRoute.Forgotten>(route -> new StackPane()) { }
        );

        assertEquals(new PartialRoute.One(), sealedController.getCurrentRoute());
        assertEquals(1, host.getChildren().size());
    }
}
