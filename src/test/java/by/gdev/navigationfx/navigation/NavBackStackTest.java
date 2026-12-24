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
 * Нюансы истории, которая теперь принадлежит приложению: {@link ObservableList}
 * записывает каждое посещение, а не множество различных маршрутов. Режим
 * «один экран на равные данные» — политика вызова, а не свойство рендерера.
 *
 * <p>Правило, которое проверяет каждый тест, названо в его комментарии.
 */
class NavBackStackTest {

    /** Маршруты уровня: без данных, с данными и с адресом вложенного экрана. */
    sealed interface StackRoute extends NavRoute {

        /** Экран без данных. */
        record Plain() implements StackRoute { }

        /** Экран с данными. */
        record Greeting(String name) implements StackRoute { }

        /** Экран-вкладка с идентификатором. */
        record Detail(String id) implements StackRoute { }
    }

    /** Родительский узел каждого экрана; тип различает, чей это узел. */
    static class Screen extends StackPane { }

    private ObservableList<StackRoute> backStack;
    private final List<Screen> createdScreens = new ArrayList<>();

    @BeforeEach
    void setUp() {
        backStack = FXCollections.observableArrayList(new StackRoute.Plain());
    }

    /** Записи уровня: фабрики считаются созданными, только когда экран показан. */
    @SuppressWarnings("unchecked")
    private NavEntry<? extends StackRoute>[] entries() {
        return new NavEntry[]{
                new NavEntry<StackRoute.Plain>(route -> createScreen()) { },
                new NavEntry<StackRoute.Greeting>(route -> createScreen()) { },
                new NavEntry<StackRoute.Detail>(route -> createScreen()) { }
        };
    }

    /** Созданный узел экрана — по их числу тесты отличают показанные экраны от тех, что стояли в середине истории. */
    private Screen createScreen() {
        Screen screen = new Screen();
        createdScreens.add(screen);
        return screen;
    }

    /**
     * Политика «один экран»: тот же маршрут с равными данными не удлиняет историю.
     *
     * <p>Рендерер этого не делает — список мутирует приложение, и решение о режиме
     * живёт здесь же, в одном шагове вызова.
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
        // Правило: история — список, а не множество. Три входа с равными данными дают
        // три записи, и чтобы вернуться на старт, нужно три «назад».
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
        // Правило: value-режим получается одной строкой на стороне вызова — там, где
        // приложение решает, что повторный вход это тот же экран.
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
        // Правило: замена верхнего элемента (replace) не углубляет историю, но даёт
        // новый узел — идентичность визита привязана к экземпляру маршрута.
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
        // Правило: setAll — это clear плюс addAll одним изменением, поэтому рендерер
        // видит только новый верхний элемент: узлы середины истории не создаются.
        NavHost<StackRoute> host = createHost();

        backStack.setAll(new StackRoute.Plain(), new StackRoute.Greeting("Ann"), new StackRoute.Detail("1"));

        assertEquals(3, backStack.size());
        assertEquals(new StackRoute.Detail("1"), backStack.getLast());
        assertEquals(2, createdScreens.size());
        assertSame(createdScreens.get(1), shownNode(host));
    }

    @Test
    void mutatingTheMiddleLeavesTheShownScreenAlone() {
        // Правило: показан ровно последний элемент; удаление из середины историю
        // укорачивает, а экран не меняет.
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
