package by.gdev.navigationfx;

import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;

/**
 * Контейнер навигации одного уровня: реестр маршрутов, показ одного активного
 * {@link Node}, история для {@link NavController#navigateBack()}.
 * <p>
 * Хост — сам узел: наследник {@link StackPane}, который передают в
 * {@link javafx.scene.Scene} или вкладывают в другой узел вместо того, чтобы
 * отдавать ему контейнер извне. Узлы маршрутов создаются лениво через
 * {@link NavEntry#nodeSupplier()}, переиспользуются (идентификация по
 * {@link Node#setUserData(Object)} = ключ маршрута) и лежат в
 * {@link #getChildren()} до конца жизни хоста.
 * <p>
 * История — множество различных {@link NavRoute}, а не список посещений: повторный
 * вход на тот же маршрут с равными аргументами её не удлиняет. От того, как
 * {@link NavArgs} реализуют равенство, зависит, схлопнётся ли повтор или маршрут
 * разложится в стек; контракт аргументов описан в {@link NavArgs}.
 * <p>
 * Хост — единственный владелец {@code visible} и {@code managed} показанного
 * узла: {@link #navigateTo} включает их на входе и снимает с предыдущего узла,
 * сам узел из {@code Pane} не удаляется. Экран, которому нужно управлять
 * видимостью своего содержимого, обязан быть контейнером, а не этим содержимым,
 * иначе хост перезапишет его состояние при следующем входе на маршрут.
 * <p>
 * Каждая запись реестра знает тип своих аргументов ({@link NavEntry#argsClass()}),
 * поэтому переход с аргументами чужого типа падает громко в {@link #navigateTo}, а
 * не тихо пропускает доставку.
 */
public class NavHost extends StackPane {

    /** Реестр «ключ маршрута → его запись (фабрика узла и тип аргументов)». */
    private final Map<String, NavEntry<?>> navRegistry = new HashMap<>();

    /**
     * История различных маршрутов вместе с их аргументами: шаг назад восстанавливает
     * не только ключ, но и данные того маршрута.
     *
     * <p>Это {@link LinkedHashSet}, а не список: повторный вход на тот же маршрут с
     * теми же значениями не удлиняет историю, а {@code addLast} переносит уже
     * присутствующий маршрут в конец — поэтому последний элемент всегда равен
     * показанному сейчас.
     */
    private final LinkedHashSet<NavRoute> backStack = new LinkedHashSet<>();

    /** Узел, показанный сейчас; нужен, чтобы снять его видимость при переходе. */
    private Node currentNode = null;

    /**
     * Регистрирует записи, проверяет ключи и сразу открывает {@code startPage}.
     * Привязывает к себе {@code navController}, поэтому публичный вход в хост —
     * только через {@link #create}.
     */
    private NavHost(
            NavRoute startPage,
            NavController navController,
            NavEntry<?>... navEntryArray
    ) {
        navController.setNavHost(this);

        for (NavEntry<?> navEntry : navEntryArray) {
            if (navEntry == null) {
                throw new IllegalArgumentException("[NavHost] NavEntry is null");
            }

            if (navEntry.key() == null) {
                throw new IllegalArgumentException("[NavHost] NavEntry key is null");
            }

            if (navRegistry.putIfAbsent(navEntry.key(), navEntry) != null) {
                throw new IllegalArgumentException("[NavHost] Duplicate NavEntry key found: " + navEntry.key());
            }
        }

        navigateTo(startPage);
    }

    /**
     * Создаёт хост и сразу выполняет переход на {@code startPage}.
     */
    public static NavHost create(
            NavRoute startPage,
            NavController navController,
            NavEntry<?>... navEntryArray
    ) {
        return new NavHost(
                startPage,
                navController,
                navEntryArray
        );
    }

    /**
     * Создаёт хост; стартовый маршрут — первый элемент {@code navEntryArray}.
     */
    public static NavHost create(
            NavController navController,
            NavEntry<?>... navEntryArray
    ) {
        if (navEntryArray == null || navEntryArray.length == 0) {
            throw new IllegalArgumentException("[NavHost] Can not find element to open. NavEntry array is blank");
        }

        return new NavHost(
                new NavRoute(navEntryArray[0].key()),
                navController,
                navEntryArray
        );
    }

    /**
     * Показывает узел маршрута: берёт уже созданный по {@code key} (узел один на
     * ключ, аргументы второй страницы не создают) либо создаёт его через
     * {@link NavEntry#nodeSupplier()}; передаёт экрану аргументы в
     * {@link ParameterizedNavigate#setValues(NavArgs)}, скрывает предыдущий узел и
     * обновляет историю: маршрут оказывается в её конце — как новый, так и уже
     * присутствовавший, который для этого переносится.
     *
     * <p>Данные маршрута проверяются против типа, объявленного записью реестра, и
     * до создания узла: неверный тип не оставляет ни показанного экрана, ни шага
     * истории.
     *
     * @param navRoute ключ реестра и его аргументы
     * @throws IllegalArgumentException если такого ключа в реестре нет; если
     *                                  {@link NavArgs} маршрута не являются типом
     *                                  этой записи; если маршруту дали данные, а
     *                                  экран их принять не может
     */
    protected void navigateTo(NavRoute navRoute) {
        String key = navRoute.key();

        NavEntry<?> navEntry = navRegistry.get(key);
        if (navEntry == null) {
            throw new IllegalArgumentException("[NavHost] call not exists page key: " + key);
        }

        NavArgs args = navRoute.args();
        if (!navEntry.argsClass().isInstance(args)) {
            throw new IllegalArgumentException(
                    "[NavHost] page key: " + key + " takes args of type: "
                            + navEntry.argsClass().getSimpleName()
                            + ", but the route carries: " + args.getClass().getSimpleName()
            );
        }

        ObservableList<Node> children = getChildren();
        Optional<Node> optionalNode = children.stream()
                .filter(node -> key.equals(node.getUserData()))
                .findFirst();

        Node toFrontNode = optionalNode.orElseGet(() -> {
            Node newNode = navEntry.nodeSupplier().get();
            newNode.setUserData(key);
            children.add(newNode);
            return newNode;
        });

        if (args != NavArgs.NONE && !(toFrontNode instanceof ParameterizedNavigate)) {
            throw new IllegalArgumentException(
                    "[NavHost] page key: " + key + " is entered with args of type: "
                            + args.getClass().getSimpleName()
                            + ", but its screen does not implement ParameterizedNavigate — the data would be dropped"
            );
        }

        if (toFrontNode instanceof ParameterizedNavigate navigateArgs) {
            navigateArgs.setValues(args);
        }

        toFrontNode.setVisible(true);
        toFrontNode.setManaged(true);
        toFrontNode.toFront();

        if (currentNode != null && toFrontNode != currentNode) {
            currentNode.setVisible(false);
            currentNode.setManaged(false);
        }

        currentNode = toFrontNode;

        backStack.addLast(navRoute);
    }

    /**
     * Шаг назад: снимает текущий маршрут и следующий за ним, затем открывает
     * следующий — вместе с его аргументами, потому что в истории лежат целые
     * {@link NavRoute}. Открытие возвращает снятый маршрут в конец истории, так
     * что стек становится короче ровно на одну запись.
     *
     * @return {@code false}, если отступать некуда — в истории только стартовый маршрут
     */
    protected boolean navigateBack() {
        if (backStack.size() <= 1) {
            return false;
        }
        backStack.removeLast();
        NavRoute lastNavRoute = backStack.removeLast();
        navigateTo(lastNavRoute);
        return true;
    }

    /** Ключ маршрута, открытого сейчас. */
    protected String getCurrentNavEntryKey() {
        return backStack.getLast().key();
    }

    /** Экран, принимающий аргументы при каждом {@link #navigateTo(NavRoute)} на свой ключ. */
    public interface ParameterizedNavigate<T extends NavArgs> {

        /**
         * Применяет данные перехода. Вызывается и при первом показе узла, и при
         * каждом повторном входе на тот же ключ — узел при этом не пересоздаётся.
         *
         * @param args аргументы маршрута
         */
        void setValues(T args);
    }
}
