package by.gdev.navigationfx;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Нюансы истории ({@code backStack}): она хранит множество различных маршрутов
 * ({@link java.util.LinkedHashSet}), а не список посещений. Дедупликация истории и
 * переиспользование узла держатся на одном и том же — на равенстве {@link NavRoute}
 * по значениям.
 *
 * <p>Правило, которое проверяет каждый тест, названо в его комментарии.
 */
class NavBackStackTest {

    /** Маршруты уровня: экран без данных и экран с данными. */
    sealed interface StackRoute extends NavRoute {

        /** Экран без данных. */
        record Plain() implements StackRoute { }

        /** Экран с данными. */
        record Greeting(String name) implements StackRoute { }
    }

    /**
     * Маршрут вне {@code sealed}-иерархии и без {@code equals} по значениям: каждый
     * его экземпляр равен только себе.
     */
    static final class VisitRoute implements NavRoute {

        final String value;

        VisitRoute(String value) {
            this.value = value;
        }
    }

    /** Экран с данными: данные приходят в конструктор из маршрута. */
    static class GreetingScreen extends StackPane {

        final String name;

        GreetingScreen(String name) {
            this.name = name;
        }
    }

    private NavHost host;
    private NavController controller;
    private final List<GreetingScreen> createdGreetingScreens = new ArrayList<>();
    private final List<StackPane> createdVisitScreens = new ArrayList<>();

    @BeforeEach
    void setUp() {
        controller = new NavController();
    }

    /** Реестр трёх экранов: без данных, с данными и с маршрутом-посещением. */
    private NavEntry<?>[] entries() {
        return new NavEntry<?>[]{
                new NavEntry<StackRoute.Plain>(route -> new StackPane()) { },
                new NavEntry<StackRoute.Greeting>(route -> {
                    GreetingScreen screen = new GreetingScreen(route.name());
                    createdGreetingScreens.add(screen);
                    return screen;
                }) { },
                new NavEntry<VisitRoute>(route -> {
                    StackPane screen = new StackPane();
                    createdVisitScreens.add(screen);
                    return screen;
                }) { }
        };
    }

    /** Экран с данными, созданный для этих данных. */
    private GreetingScreen greetingScreen(String name) {
        return createdGreetingScreens.stream()
                .filter(screen -> screen.name.equals(name))
                .findFirst()
                .orElseThrow();
    }

    /** Узел, показанный сейчас — видимый узел в контейнере ровно один. */
    private Node shownNode() {
        return host.getChildren().stream()
                .filter(Node::isVisible)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void routeEqualityComesFromTheRecordAndNotFromIdentity() {
        // Правило: равенство маршрутов решает всё — у record-ов оно по значениям, у
        // класса без equals каждый экземпляр равен только себе.
        assertEquals(new StackRoute.Plain(), new StackRoute.Plain());
        assertEquals(new StackRoute.Greeting("Ann"), new StackRoute.Greeting("Ann"));
        assertNotEquals(new VisitRoute("x"), new VisitRoute("x"));
    }

    @Test
    void repeatEntryWithEqualRouteDoesNotGrowHistory() {
        // Правило: повторный вход на маршрут с равными данными историю не удлиняет —
        // из plain→greeting(Ann)→plain→greeting(Ann) один «назад» возвращается в
        // plain, а второй уже не меняет ничего.
        host = NavHost.create(new StackRoute.Plain(), controller, entries());
        controller.navigateTo(new StackRoute.Greeting("Ann"));
        controller.navigateTo(new StackRoute.Plain());
        controller.navigateTo(new StackRoute.Greeting("Ann"));

        controller.navigateBack();
        assertEquals(new StackRoute.Plain(), controller.getCurrentRoute());

        // Без дедупликации история была бы списком [P,G,P,G], и второй «назад»
        // снова показал бы greeting.
        controller.navigateBack();
        assertEquals(new StackRoute.Plain(), controller.getCurrentRoute());
    }

    @Test
    void reenteredRouteMovesToEndSoLastElementIsTheShownScreen() {
        // Правило: addLast переносит уже присутствующий маршрут в конец, поэтому
        // getCurrentRoute всегда равен показанному экрану, а «назад» после
        // plain→greeting(Ann)→plain ведёт в greeting, а не в plain.
        host = NavHost.create(new StackRoute.Plain(), controller, entries());
        controller.navigateTo(new StackRoute.Greeting("Ann"));
        controller.navigateTo(new StackRoute.Plain());

        assertEquals(new StackRoute.Plain(), controller.getCurrentRoute());

        controller.navigateBack();
        assertEquals(new StackRoute.Greeting("Ann"), controller.getCurrentRoute());
        assertSame(greetingScreen("Ann"), shownNode());
    }

    @Test
    void sameRouteWithDifferentValuesStacksAndKeepsItsOwnNode() {
        // Правило: тот же экран с другими данными — другая запись истории и другой
        // узел: входы стекаются, а «назад» снимает верхний и возвращает узел, который
        // создавался со своими данными.
        host = NavHost.create(new StackRoute.Greeting("Ann"), controller, entries());
        controller.navigateTo(new StackRoute.Greeting("Bob"));

        assertEquals(2, createdGreetingScreens.size());
        assertSame(greetingScreen("Bob"), shownNode());

        controller.navigateBack();

        assertEquals(new StackRoute.Greeting("Ann"), controller.getCurrentRoute());
        assertSame(greetingScreen("Ann"), shownNode());
        assertEquals(2, host.getChildren().size());
    }

    @Test
    void routeWithoutValueEqualityBecomesAVisitList() {
        // Нюанс-ловушка: класс маршрута без equals/hashCode по значениям не падает —
        // история молча вырождается в список посещений, и одинаковые данные в двух
        // экземплярах закрываются двумя «назад» вместо одного.
        VisitRoute firstVisit = new VisitRoute("x");
        VisitRoute secondVisit = new VisitRoute("x");
        host = NavHost.create(new StackRoute.Plain(), controller, entries());
        controller.navigateTo(firstVisit);
        controller.navigateTo(new StackRoute.Plain());
        controller.navigateTo(secondVisit);

        assertEquals(2, createdVisitScreens.size());

        controller.navigateBack();
        assertEquals(new StackRoute.Plain(), controller.getCurrentRoute());

        // С record-маршрутом здесь отступать было бы уже некуда; с VisitRoute второй
        // «назад» снова показывает visit — и ровно то посещение, с которым входили
        // первым (первый «назад» снял второе посещение с истории).
        controller.navigateBack();
        assertSame(firstVisit, controller.getCurrentRoute());
        assertSame(createdVisitScreens.get(0), shownNode());
        assertNotSame(createdVisitScreens.get(0), createdVisitScreens.get(1));
    }
}
