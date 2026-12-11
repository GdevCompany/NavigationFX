package by.gdev.navigationfx;

import by.gdev.navigationfx.NavHost.NavArgs;
import by.gdev.navigationfx.NavHost.NavEntry;
import by.gdev.navigationfx.NavHost.NavRoute;
import by.gdev.navigationfx.NavHost.ParameterizedNavigate;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Нюансы истории ({@code backStack}): она хранит множество различных маршрутов
 * ({@link java.util.LinkedHashSet}), а не список посещений. Дедупликация и
 * восстановление аргументов при шаге назад держатся на равенстве {@link NavRoute}
 * по значениям, а оно — на равенстве реализаций {@link NavArgs}.
 *
 * <p>Правило, которое проверяет каждый тест, названо в его комментарии.
 */
class NavBackStackTest {

    private Pane hostPane;
    private NavController controller;
    private GreetingScreen greetingScreen;

    @BeforeEach
    void setUp() {
        hostPane = new Pane();
        controller = new NavController();
        greetingScreen = new GreetingScreen();
    }

    /** Реестр из трёх маршрутов: два без аргументов и один с аргументами. */
    private NavEntry[] entries() {
        return new NavEntry[]{
                new NavEntry("plain", PlainScreen::new),
                new NavEntry("detail", DetailScreen::new),
                new NavEntry("greeting", () -> greetingScreen)
        };
    }

    /** Узел маршрута по его ключу — так же его ищет сам {@link NavHost} (через {@code userData}). */
    private Node nodeOf(String key) {
        return hostPane.getChildren().stream()
                .filter(node -> key.equals(node.getUserData()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void repeatEntryWithEqualArgsDoesNotGrowHistory() {
        // Правило: повторный вход на тот же маршрут с равными аргументами историю
        // не удлиняет — из plain→greeting→plain→greeting один «назад» возвращается
        // в plain, а второй уже не меняет ничего.
        NavHost.create(hostPane, controller, entries());
        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));
        controller.navigateTo(new NavRoute("plain"));
        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));

        controller.navigateBack();
        assertEquals("plain", controller.getCurrentNavEntryKey());

        // Без дедупликации история была бы списком [P,G,P,G], и второй «назад»
        // снова показал бы greeting.
        controller.navigateBack();
        assertEquals("plain", controller.getCurrentNavEntryKey());
    }

    @Test
    void reenteredRouteMovesToEndSoLastElementIsTheShownScreen() {
        // Правило: addLast переносит уже присутствующий маршрут в конец, поэтому
        // getCurrentNavEntryKey всегда равен показанному экрану, а «назад» после
        // plain→greeting→plain ведёт в greeting, а не в plain.
        NavHost.create(hostPane, controller, entries());
        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));
        controller.navigateTo(new NavRoute("plain"));

        assertEquals("plain", controller.getCurrentNavEntryKey());

        controller.navigateBack();
        assertEquals("greeting", controller.getCurrentNavEntryKey());
    }

    @Test
    void sameRouteWithDifferentArgsStacksAndBackRestoresArgs() {
        // Правило: тот же экран с другими аргументами — другая запись истории:
        // входы стекаются, а «назад» снимает верхний и возвращает нижний вместе
        // с его аргументами — страница при этом остаётся одна.
        NavHost.create(
                hostPane,
                new NavRoute("greeting", new Greeting("Ann")),
                controller,
                entries()
        );
        controller.navigateTo(new NavRoute("greeting", new Greeting("Bob")));
        assertEquals(2, greetingScreen.setValuesCalls);

        controller.navigateBack();

        assertEquals("greeting", controller.getCurrentNavEntryKey());
        assertEquals(new Greeting("Ann"), greetingScreen.lastArgs);
        assertEquals(3, greetingScreen.setValuesCalls);
        assertSame(greetingScreen, nodeOf("greeting"));
        assertEquals(1, hostPane.getChildren().size());
    }

    @Test
    void noneIsTheSingleInstanceForArglessRoutes() {
        // Правило: маршрут без аргументов равен другому такому же — равенство
        // держится на единственности NavArgs.NONE. Второй анонимный NavArgs
        // вместо NONE равенство (и дедупликацию истории) ломает.
        assertEquals(new NavRoute("plain"), new NavRoute("plain"));
        assertEquals(new NavRoute("plain"), new NavRoute("plain", NavArgs.NONE));
        assertNotEquals(
                new NavRoute("plain", new NavArgs() { }),
                new NavRoute("plain", new NavArgs() { })
        );
    }

    @Test
    void argsWithoutValueEqualitySilentlyTurnHistoryIntoAVisitList() {
        // Нюанс-ловушка: реализация NavArgs без equals/hashCode по значениям не
        // падает — история молча вырождается в список посещений, и одинаковые
        // данные в двух экземплярах закрываются двумя «назад» вместо одного.
        NavHost.create(hostPane, controller, entries());
        controller.navigateTo(new NavRoute("detail", new IdentityArgs("x")));
        controller.navigateTo(new NavRoute("plain"));
        controller.navigateTo(new NavRoute("detail", new IdentityArgs("x")));

        controller.navigateBack();
        assertEquals("plain", controller.getCurrentNavEntryKey());

        // С record-аргументами здесь отступать было бы уже некуда; с IdentityArgs
        // второй «назад» снова показывает detail — маршрут продублирован в истории.
        controller.navigateBack();
        assertEquals("detail", controller.getCurrentNavEntryKey());
    }

    /** Аргументы перехода — record с равенством по значениям, как требует контракт {@link NavArgs}. */
    record Greeting(String name) implements NavArgs { }

    /**
     * Нарушение контракта {@link NavArgs}: данные те же, но равенства по значениям
     * нет — каждый экземпляр равен только себе.
     */
    static final class IdentityArgs implements NavArgs {

        private final String value;

        IdentityArgs(String value) {
            this.value = value;
        }
    }

    /** Экран без аргументов. */
    static class PlainScreen extends StackPane { }

    /**
     * Экран, принимающий любые аргументы: {@link IdentityArgs} не приводимы к
     * {@link Greeting}, поэтому у маршрута «detail» свой тип параметра.
     */
    static class DetailScreen extends StackPane implements ParameterizedNavigate<NavArgs> {

        @Override
        public void setValues(NavArgs args) { }
    }

    /** Экран с аргументами: считает входы на маршрут и запоминает последние аргументы. */
    static class GreetingScreen extends StackPane implements ParameterizedNavigate<Greeting> {

        Greeting lastArgs;
        int setValuesCalls;

        @Override
        public void setValues(Greeting args) {
            lastArgs = args;
            setValuesCalls++;
        }
    }
}
