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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Тесты поведения списка истории ({@link ObservableList}), которым управляет приложение:
 * список записывает каждое посещение, а не только уникальные маршруты. Режим
 * «не открывать повторно, если экран с такими же данными уже есть в истории»
 * реализуется в коде приложения перед добавлением в список, а не внутри {@link NavHost}.
 *
 * <p>Проверяемое правило указано в комментарии внутри каждого теста.
 */
class NavBackStackTest {

    /** Маршруты тестового уровня: без параметров, с именем и с идентификатором. */
    sealed interface StackRoute extends NavRoute {

        /** Экран без параметров. */
        record Plain() implements StackRoute { }

        /** Экран с именем пользователя. */
        record Greeting(String name) implements StackRoute { }

        /** Экран деталей с идентификатором. */
        record Detail(String id) implements StackRoute { }
    }

    /** Базовый контейнер экрана для отслеживания созданных экземпляров UI. */
    static class Screen extends StackPane { }

    private ObservableList<StackRoute> backStack;
    private final List<Screen> createdScreens = new ArrayList<>();

    @BeforeEach
    void setUp() {
        backStack = FXCollections.observableArrayList(new StackRoute.Plain());
    }

    /** Регистрация экранов уровня: фабрика вызывается только при первом показе маршрута. */
    @SuppressWarnings("unchecked")
    private NavEntry<? extends StackRoute>[] entries() {
        return new NavEntry[]{
                new NavEntry<StackRoute.Plain>(route -> createScreen()) { },
                new NavEntry<StackRoute.Greeting>(route -> createScreen()) { },
                new NavEntry<StackRoute.Detail>(route -> createScreen()) { }
        };
    }

    /** Создаёт и запоминает UI-узел, чтобы в тестах проверять, какие экраны реально были построены. */
    private Screen createScreen() {
        Screen screen = new Screen();
        createdScreens.add(screen);
        return screen;
    }

    /**
     * Пример режима «один экземпляр экрана»: повторный переход с теми же данными не добавляется в историю.
     *
     * <p>{@link NavHost} не выполняет эту проверку сам — историей управляет приложение, поэтому решение
     * о защите от дубликатов принимается в коде, который вызывает переход.
     */
    private static void openSingleTop(ObservableList<StackRoute> backStack, StackRoute navRoute) {
        if (!backStack.contains(navRoute)) {
            backStack.addLast(navRoute);
        }
    }

    private NavHost<StackRoute> createHost() {
        return new NavHost<>(backStack, entries());
    }

    private static Node shownNode(NavHost<StackRoute> host) {
        return host.getChildren().get(0);
    }

    @Test
    void listHistoryRecordsEveryVisit() {
        // Правило: история — это обычный список, а не множество уникальных элементов.
        // Три перехода с одинаковыми данными добавляют три записи, и для возврата
        // на стартовый экран нужно трижды вызвать removeLast().
        NavHost<StackRoute> host = createHost();
        backStack.addLast(new StackRoute.Greeting("Ann"));
        backStack.addLast(new StackRoute.Greeting("Ann"));
        backStack.addLast(new StackRoute.Greeting("Ann"));

        assertEquals(4, backStack.size());

        backStack.removeLast();
        backStack.removeLast();
        assertEquals(new StackRoute.Greeting("Ann"), backStack.getLast());
        assertEquals(4, createdScreens.size());
    }

    @Test
    void appSideDedupKeepsOneRecordPerValue() {
        // Правило: защиту от дубликатов по значениям (singleTop) легко сделать одной
        // проверкой перед addLast(), если приложению не нужно открывать одинаковые экраны.
        NavHost<StackRoute> host = createHost();
        openSingleTop(backStack, new StackRoute.Greeting("Ann"));
        openSingleTop(backStack, new StackRoute.Plain());
        openSingleTop(backStack, new StackRoute.Greeting("Ann"));

        assertEquals(2, backStack.size());

        backStack.removeLast();
        assertEquals(new StackRoute.Plain(), backStack.getLast());
        assertEquals(2, createdScreens.size());
    }

    @Test
    void replaceTopKeepsDepthAndShowsANewScreen() {
        // Правило: замена текущего экрана через set() сохраняет длину истории, но создаёт
        // новый UI-узел, так как объект маршрута заменён на новый.
        NavHost<StackRoute> host = createHost();
        backStack.addLast(new StackRoute.Greeting("Ann"));
        Node before = shownNode(host);

        backStack.set(backStack.size() - 1, new StackRoute.Greeting("Bob"));

        assertEquals(2, backStack.size());
        assertEquals(new StackRoute.Greeting("Bob"), backStack.getLast());
        assertNotSame(before, shownNode(host));
    }

    @Test
    void setAllJumpsToStartWithoutTouchingTheMiddle() {
        // Правило: setAll() заменяет весь список за один шаг, поэтому рендерер
        // сразу строит только новый текущий экран и не создаёт промежуточные.
        NavHost<StackRoute> host = createHost();

        backStack.setAll(new StackRoute.Plain(), new StackRoute.Greeting("Ann"), new StackRoute.Detail("1"));

        assertEquals(3, backStack.size());
        assertEquals(new StackRoute.Detail("1"), backStack.getLast());
        assertEquals(2, createdScreens.size());
        assertSame(createdScreens.get(1), shownNode(host));
    }

    @Test
    void mutatingTheMiddleLeavesTheShownScreenAlone() {
        // Правило: отображается всегда последний элемент списка; удаление записи из середины
        // сокращает историю, но не перерисовывает и не пересоздаёт текущий экран.
        NavHost<StackRoute> host = createHost();
        backStack.addLast(new StackRoute.Greeting("Ann"));
        backStack.addLast(new StackRoute.Detail("1"));
        Node shown = shownNode(host);

        backStack.remove(1);

        assertSame(shown, shownNode(host));
        assertEquals(new StackRoute.Detail("1"), backStack.getLast());
        assertEquals(2, backStack.size());
    }
}
