package by.gdev.navigationfx;

import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Контейнер навигации для одного {@link Pane}: реестр маршрутов,
 * отображение одного активного {@link Node}, история для {@link NavController#navigateBack()}.
 * <p>
 * Узлы создаются лениво через {@link NavEntry#nodeSupplier()} и переиспользуются
 * (идентификация по {@link Node#setUserData(Object)} = ключ маршрута).
 * <p>
 * История — множество различных {@link NavRoute}, а не список посещений: повторный
 * вход на тот же маршрут с равными аргументами её не удлиняет. От того, как
 * {@link NavArgs} реализуют равенство, зависит, схлопнется ли повтор или маршрут
 * разложится в стек; контракт аргументов описан в документации пакета.
 * <p>
 * Хост — единственный владелец {@code visible} и {@code managed} показанного
 * узла: {@link #navigateTo} включает их на входе и снимает с предыдущего узла,
 * сам узел из {@code Pane} не удаляется. Экран, которому нужно управлять
 * видимостью своего содержимого, обязан быть контейнером, а не этим содержимым,
 * иначе хост перезапишет его состояние при следующем входе на маршрут.
 */
public class NavHost {

    /** {@code Pane}, в котором хост держит и переключает узлы. */
    private final Pane controlledPane;

    /** Реестр «ключ маршрута → его фабрика узла». */
    private final Map<String, NavEntry> navRegistry = new HashMap<>();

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
            Pane controlledPane,
            NavRoute startPage,
            NavController navController,
            NavEntry... navEntryArray
    ) {
        this.controlledPane = controlledPane;
        navController.setNavHost(this);

        for (NavEntry navEntry : navEntryArray) {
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
            Pane controlledPane,
            NavRoute startPage,
            NavController navController,
            NavEntry... navEntryArray
    ) {
        return new NavHost(
                controlledPane,
                startPage,
                navController,
                navEntryArray
        );
    }

    /**
     * Создаёт хост; стартовый маршрут — первый элемент {@code navEntryArray}.
     */
    public static NavHost create(
            Pane controlledPane,
            NavController navController,
            NavEntry... navEntryArray
    ) {
        if (navEntryArray == null || navEntryArray.length == 0) {
            throw new IllegalArgumentException("[NavHost] Can not find element to open. NavEntry array is blank");
        }

        return new NavHost(
                controlledPane,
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
     * @param navRoute ключ реестра и его аргументы
     * @throws IllegalArgumentException если такого ключа в реестре нет
     */
    protected void navigateTo(NavRoute navRoute) {
        String key = navRoute.key();

        if (!navRegistry.containsKey(key)) {
            throw new IllegalArgumentException("[NavHost] call not exists page key: " + key);
        }

        ObservableList<Node> children = controlledPane.getChildren();
        Optional<Node> optionalNode = children.stream()
                .filter(node -> key.equals(node.getUserData()))
                .findFirst();

        Node toFrontNode = optionalNode.orElseGet(() -> {
            Node newNode = navRegistry.get(key).nodeSupplier().get();
            newNode.setUserData(key);
            children.add(newNode);
            return newNode;
        });

        NavArgs args = navRoute.args();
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

    /**
     * Ключ маршрута и фабрика его UI-узла.
     *
     * @param key          стабильный идентификатор страницы в реестре и в {@code userData} узла
     * @param nodeSupplier создание узла; вызывается один раз на ключ
     */
    public record NavEntry(
            String key,
            Supplier<Node> nodeSupplier
    ) { }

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

    /**
     * Целевой маршрут: ключ реестра и необязательные аргументы.
     *
     * @param key  ключ {@link NavEntry} в реестре хоста
     * @param args данные перехода либо {@link NavArgs#NONE}
     */
    public record NavRoute(
            String key,
            NavArgs args
    ) {
        /** Переход без данных. */
        public NavRoute(String key) {
            this(key, NavArgs.NONE);
        }
    }

    /**
     * Маркер аргументов навигации; {@link #NONE} — переход без данных.
     *
     * <p>Реализации — неизменяемые {@code record}'ы с равенством и хешем по значениям.
     * Это требование, а не рекомендация: история сравнивает маршруты целиком, и от того,
     * равны ли два набора аргументов, зависит, сожмётся ли повторный вход в один шаг
     * «назад». Класс без {@code equals}/{@code hashCode} по значениям молча вернёт
     * удвоение истории, а изменяемый аргумент ломает сам набор: его элемент перестаёт
     * находиться по хешу.
     */
    public interface NavArgs {

        /**
         * Переход без данных. Равенство таких маршрутов держится на единственности
         * экземпляра — сравнение идёт по идентичности, поэтому второй
         * {@code new NavArgs() {}} вместо {@code NONE} дедупликацию сломает.
         */
        NavArgs NONE = new NavArgs() {};
    }
}