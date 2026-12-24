package by.gdev.navigationfx;

import by.gdev.navigationfx.NavHost.NavEntry;
import by.gdev.navigationfx.NavHost.ParameterizedNavigate;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Как пользоваться навигацией: сборка реестра маршрутов, ленивое создание и
 * переиспользование узлов, принадлежность видимости хосту, доставка аргументов,
 * шаг назад, независимость двух хостов и ошибки контракта.
 *
 * <p>Правило, которое проверяет каждый тест, названо в его комментарии.
 */
class NavHostUsageTest {

    private NavHost host;
    private NavController controller;
    private GreetingScreen greetingScreen;

    @BeforeEach
    void setUp() {
        controller = new NavController();
        greetingScreen = new GreetingScreen();
    }

    /** Реестр из двух маршрутов: экран без аргументов и экран с аргументами. */
    private NavEntry[] entries() {
        return new NavEntry[]{
                new NavEntry("plain", PlainScreen::new),
                new NavEntry("greeting", () -> greetingScreen)
        };
    }

    /** Узел маршрута по его ключу — так же его ищет сам {@link NavHost} (через {@code userData}). */
    private Node nodeOf(String key) {
        return host.getChildren().stream()
                .filter(node -> key.equals(node.getUserData()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void createOpensTheFirstRegisteredRoute() {
        // Правило: create(controller, entries...) открывает первый элемент массива —
        // его узел создаётся сразу и становится видимым.
        host = NavHost.create(controller, entries());

        assertEquals("plain", controller.getCurrentNavEntryKey());
        assertEquals(1, host.getChildren().size());
        assertTrue(nodeOf("plain").isVisible());
        assertTrue(nodeOf("plain").isManaged());
    }

    @Test
    void createWithExplicitStartRouteDeliversArgsOnFirstShow() {
        // Правило: стартовый маршрут задаётся явно вместе с аргументами; экран
        // реализует ParameterizedNavigate и получает их уже при первом показе.
        host = NavHost.create(
                new NavRoute("greeting", new Greeting("Ann")),
                controller,
                entries()
        );

        assertEquals("greeting", controller.getCurrentNavEntryKey());
        assertEquals(new Greeting("Ann"), greetingScreen.lastArgs);
        assertEquals(1, greetingScreen.setValuesCalls);
    }

    @Test
    void nodeIsCreatedLazilyOnFirstNavigate() {
        // Правило: узел маршрута не существует до первого navigateTo на его ключ.
        host = NavHost.create(controller, entries());
        assertTrue(host.getChildren().stream()
                .noneMatch(node -> "greeting".equals(node.getUserData())));

        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));

        assertSame(greetingScreen, nodeOf("greeting"));
        assertEquals(new Greeting("Ann"), greetingScreen.lastArgs);
        assertTrue(greetingScreen.isVisible());
    }

    @Test
    void hostOwnsVisibilityOfTheShownNode() {
        // Правило: visible/managed показанного узла принадлежат хосту —
        // предыдущий узел скрывается, но из контейнера не удаляется.
        host = NavHost.create(controller, entries());
        Node plainNode = nodeOf("plain");

        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));

        assertFalse(plainNode.isVisible());
        assertFalse(plainNode.isManaged());
        assertTrue(host.getChildren().contains(plainNode));
        assertTrue(greetingScreen.isVisible());
        assertTrue(greetingScreen.isManaged());
    }

    @Test
    void oneNodePerKeyAndSetValuesOnEveryEntry() {
        // Правило: узел один на ключ маршрута — повторный вход не создаёт второй
        // экземпляр, а только приносит экрану новые аргументы через setValues.
        host = NavHost.create(controller, entries());

        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));
        controller.navigateTo(new NavRoute("plain"));
        controller.navigateTo(new NavRoute("greeting", new Greeting("Bob")));

        assertEquals(2, host.getChildren().size());
        assertSame(greetingScreen, nodeOf("greeting"));
        assertEquals(2, greetingScreen.setValuesCalls);
        assertEquals(new Greeting("Bob"), greetingScreen.lastArgs);
    }

    @Test
    void navigateBackShowsThePreviousRoute() {
        // Правило: «назад» показывает предыдущий маршрут и прячет текущий.
        host = NavHost.create(controller, entries());
        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));

        controller.navigateBack();

        assertEquals("plain", controller.getCurrentNavEntryKey());
        assertTrue(nodeOf("plain").isVisible());
        assertFalse(greetingScreen.isVisible());
    }

    @Test
    void navigateBackOnTheStartRouteChangesNothing() {
        // Правило: на стартовом маршруте отступать некуда — «назад» ничего не меняет.
        host = NavHost.create(controller, entries());

        controller.navigateBack();

        assertEquals("plain", controller.getCurrentNavEntryKey());
        assertTrue(nodeOf("plain").isVisible());
    }

    @Test
    void twoHostsKeepIndependentHistories() {
        // Правило: у каждого хоста своя история — «назад» одного не трогает другой.
        NavController secondController = new NavController();
        host = NavHost.create(controller, entries());
        NavHost secondHost = NavHost.create(
                secondController,
                new NavEntry("plain", PlainScreen::new),
                new NavEntry("greeting", GreetingScreen::new)
        );
        controller.navigateTo(new NavRoute("greeting", new Greeting("Ann")));
        secondController.navigateTo(new NavRoute("greeting", new Greeting("Bob")));

        controller.navigateBack();

        assertEquals("plain", controller.getCurrentNavEntryKey());
        assertEquals("greeting", secondController.getCurrentNavEntryKey());
        assertSame(greetingScreen, nodeOf("greeting"));
        assertFalse(secondHost.getChildren().isEmpty());
    }

    @Test
    void contractViolationsFailLoudly() {
        // Правило: каждое нарушение контракта — IllegalArgumentException,
        // а не молчаливое поведение.
        host = NavHost.create(controller, entries());

        // Переход на незарегистрированный ключ.
        assertThrows(
                IllegalArgumentException.class,
                () -> controller.navigateTo(new NavRoute("absent"))
        );
        // Дубликат ключа в реестре.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(
                        new NavController(),
                        new NavEntry("same", PlainScreen::new),
                        new NavEntry("same", PlainScreen::new)
                )
        );
        // Null-запись в реестре.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(
                        new NavController(),
                        new NavEntry("plain", PlainScreen::new),
                        null
                )
        );
        // Null-ключ записи.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(
                        new NavController(),
                        new NavEntry(null, PlainScreen::new)
                )
        );
        // Пустой реестр — открывать нечего.
        assertThrows(
                IllegalArgumentException.class,
                () -> NavHost.create(new NavController())
        );
    }

    /** Аргументы перехода — record с равенством по значениям, как требует контракт {@link NavArgs}. */
    record Greeting(String name) implements NavArgs { }

    /** Экран без аргументов. */
    static class PlainScreen extends StackPane { }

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
