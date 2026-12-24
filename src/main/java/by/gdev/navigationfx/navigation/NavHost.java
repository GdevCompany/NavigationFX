package by.gdev.navigationfx.navigation;

import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Контейнер-рендерер для одного уровня навигации: отображает UI-узел последнего маршрута из истории.
 * <p>
 * История переходов ({@link ObservableList}) создаётся и хранится в вашем приложении, а в {@code NavHost}
 * передаётся как источник данных. У библиотеки нет отдельных методов вроде {@code navigate()} или {@code pop()}:
 * вы управляете навигацией напрямую через список ({@code addLast}, {@code removeLast}, {@code setAll} и т. д.).
 * <p>
 * Экраны создаются лениво через {@link NavEntry#nodeFactory()} и кэшируются, пока их маршрут лежит в истории.
 * Кэш привязан к <b>ссылке на конкретный объект</b> маршрута, а не к его классу или {@code equals()}:
 * <ul>
 *     <li>Два разных объекта с одинаковыми значениями полей — это два независимых экрана со своим состоянием.</li>
 *     <li>Один и тот же объект, добавленный в список дважды, ссылается на один и тот же экземпляр экрана.</li>
 * </ul>
 * <p>
 * Как только маршрут удаляется из истории, его узел удаляется из кэша. Для записей с отключённым кэшем
 * ({@code new NavEntry<HeavyRoute>(false, …) { }}) узел создаётся заново при каждом показе.
 * <p>
 * В {@link #getChildren()} хоста всегда находится только один активный узел ({@code getChildren().setAll(top)}).
 * Хост не изменяет свойства {@code visible} и {@code managed} отображаемого экрана.
 * <p>
 * При создании хост проверяет полноту конфигурации (fail-fast): если маршруты объединены в {@code sealed}-иерархию,
 * но для одного из экранов не передан {@link NavEntry}, конструктор сразу выбросит {@link IllegalStateException}.
 *
 * @param <R> базовый тип маршрутов этого уровня навигации
 */
public class NavHost<R extends NavRoute> extends StackPane {

    /** Реестр соответствий «класс маршрута → правило создания экрана». */
    private final Map<Class<? extends NavRoute>, NavEntry<?>> navRegistry = new HashMap<>();

    /** Список истории навигации; принадлежит приложению, хост только подписывается на его изменения. */
    private final ObservableList<? extends R> backStack;

    /**
     * Кэш созданных экранов: «экземпляр маршрута → его {@link Node}».
     *
     * <p>Используется {@link IdentityHashMap} для сравнения маршрутов строго по ссылке. Это гарантирует,
     * что два разных визита на экран с одинаковыми параметрами не перезапишут состояние друг друга.
     */
    private final IdentityHashMap<R, Node> nodeCache = new IdentityHashMap<>();

    /** Слушатель изменений списка истории для автоматической перерисовки активного экрана. */
    private final InvalidationListener backStackListener = _ -> render();

    /**
     * Ссылка на маршрут, отображаемый в данный момент.
     *
     * <p>Позволяет игнорировать изменения в глубине истории (например, удаление элемента из середины списка),
     * чтобы не пересоздавать текущий экран (особенно важно для экранов с отключённым кэшем).
     */
    private R currentRoute = null;

    /**
     * Регистрирует записи экранов, проверяет корректность графа, подписывается на историю
     * и сразу отображает её последний элемент.
     *
     * @param backStack     список истории переходов (первый элемент — стартовый экран, последний — текущий)
     * @param navEntryArray правила создания экранов для всех маршрутов этого уровня
     * @throws IllegalArgumentException если передана {@code null}-запись, обнаружены дубликаты для одного класса
     *                                  маршрута или в стартовой истории есть незарегистрированный маршрут
     * @throws IllegalStateException    если в {@code sealed}-иерархии маршрутов есть экран, для которого не передан {@link NavEntry}
     */
    @SafeVarargs
    public NavHost(
            ObservableList<? extends R> backStack,
            NavEntry<? extends R>... navEntryArray
    ) {
        this.backStack = Objects.requireNonNull(backStack, "[NavHost] backStack is null");

        for (NavEntry<? extends R> navEntry : navEntryArray) {
            if (navEntry == null) {
                throw new IllegalArgumentException("[NavHost] NavEntry is null");
            }

            if (navRegistry.putIfAbsent(navEntry.routeClass(), navEntry) != null) {
                throw new IllegalArgumentException(
                        "[NavHost] Duplicate NavEntry for route: " + navEntry.routeClass().getName()
                );
            }
        }

        validateSealedCoverage();
        validateHistory();

        this.backStack.addListener(backStackListener);
        render();
    }

    /**
     * Отписывает {@code NavHost} от обновлений списка {@code backStack}.
     *
     * <p>Вызывайте этот метод, если {@code NavHost} удаляется из интерфейса, а сам список {@code backStack}
     * продолжает жить в приложении, чтобы избежать утечек памяти.
     */
    public void dispose() {
        backStack.removeListener(backStackListener);
    }

    /**
     * Синхронизирует отображаемый экран с текущим состоянием истории: очищает кэш от удалённых маршрутов
     * и показывает узел для последнего элемента списка.
     *
     * @throws IllegalArgumentException если для класса верхнего маршрута не зарегистрирован {@link NavEntry}
     */
    private void render() {
        nodeCache.keySet().retainAll(routesInHistory());

        if (backStack.isEmpty()) {
            currentRoute = null;
            getChildren().clear();
            return;
        }

        R topRoute = Objects.requireNonNull(backStack.getLast(), "[NavHost] route in backStack is null");
        if (topRoute == currentRoute) {
            return;
        }

        NavEntry<?> navEntry = entryFor(topRoute);
        Node topNode = navEntry.isCacheable()
                ? nodeCache.computeIfAbsent(topRoute, navRoute -> buildNode(navEntry, navRoute))
                : buildNode(navEntry, topRoute);

        currentRoute = topRoute;
        getChildren().setAll(topNode);
    }

    /**
     * Возвращает множество ссылок на объекты маршрутов, присутствующие в истории.
     *
     * <p>Используется {@link IdentityHashMap}, чтобы метод {@code retainAll} при очистке кэша сравнивал
     * маршруты строго по ссылке, а не по {@code equals()}.
     */
    private Set<R> routesInHistory() {
        Set<R> alive = Collections.newSetFromMap(new IdentityHashMap<R, Boolean>());
        alive.addAll(backStack);
        return alive;
    }

    /**
     * Находит запись реестра для класса переданного маршрута.
     *
     * @throws IllegalArgumentException если маршрут не был зарегистрирован в конструкторе
     */
    private NavEntry<?> entryFor(R navRoute) {
        NavEntry<?> navEntry = navRegistry.get(navRoute.getClass());
        if (navEntry == null) {
            throw new IllegalArgumentException(
                    "[NavHost] call not exists page route: " + navRoute.getClass().getName()
            );
        }
        return navEntry;
    }

    /**
     * Создаёт UI-узел с помощью фабрики из записи реестра.
     */
    @SuppressWarnings("unchecked")
    private Node buildNode(NavEntry<?> navEntry, R navRoute) {
        return ((NavEntry<R>) navEntry).nodeFactory().apply(navRoute);
    }

    /**
     * Проверяет, что все маршруты, уже находящиеся в стартовой истории, зарегистрированы в реестре.
     *
     * @throws IllegalArgumentException если в начальной истории найден {@code null} или неизвестный маршрут
     */
    private void validateHistory() {
        for (R navRoute : backStack) {
            if (navRoute == null) {
                throw new IllegalArgumentException("[NavHost] route in backStack is null");
            }

            if (!navRegistry.containsKey(navRoute.getClass())) {
                throw new IllegalArgumentException(
                        "[NavHost] backStack starts with a route without NavEntry: " + navRoute.getClass().getName()
                );
            }
        }
    }

    /**
     * Проверяет полноту {@code sealed}-иерархии маршрутов: для каждого конечного подкласса должна быть
     * зарегистрирована своя запись {@link NavEntry}.
     *
     * @throws IllegalStateException если один из экранов {@code sealed}-иерархии забыли зарегистрировать
     */
    private void validateSealedCoverage() {
        findCommonSealedRoot(navRegistry.keySet())
                .ifPresent(sealedRoot -> validateSealedLeaves(sealedRoot, navRegistry.keySet()));
    }

    /**
     * Находит ближайшего общего {@code sealed}-предка для всех зарегистрированных классов маршрутов.
     *
     * <p>Проверка только ближайшего общего предка позволяет вложенным графам навигации проверять
     * полноту только своих экранов, не затрагивая маршруты внешнего уровня.
     *
     * @param routeClasses классы зарегистрированных маршрутов
     * @return ближайший общий {@code sealed}-предок или {@link Optional#empty()}, если маршруты
     *         реализуют {@link NavRoute} напрямую
     */
    private Optional<Class<?>> findCommonSealedRoot(Set<Class<? extends NavRoute>> routeClasses) {
        Set<Class<?>> commonSealedAncestors = null;

        for (Class<? extends NavRoute> routeClass : routeClasses) {
            Set<Class<?>> sealedAncestors = collectSealedAncestors(routeClass);
            if (commonSealedAncestors == null) {
                commonSealedAncestors = new LinkedHashSet<>(sealedAncestors);
            } else {
                commonSealedAncestors.retainAll(sealedAncestors);
            }
        }

        if (commonSealedAncestors == null || commonSealedAncestors.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(commonSealedAncestors.iterator().next());
    }

    /**
     * Собирает всех {@code sealed}-предков маршрута (суперклассы и интерфейсы в иерархии {@link NavRoute})
     * в порядке от ближайшего к самому дальнему.
     */
    private Set<Class<?>> collectSealedAncestors(Class<? extends NavRoute> routeClass) {
        Set<Class<?>> sealedAncestors = new LinkedHashSet<>();

        Class<?> superclass = routeClass.getSuperclass();
        while (superclass != null && NavRoute.class.isAssignableFrom(superclass)) {
            if (superclass.isSealed()) {
                sealedAncestors.add(superclass);
            }
            superclass = superclass.getSuperclass();
        }

        collectSealedInterfaces(routeClass, sealedAncestors);
        return sealedAncestors;
    }

    /**
     * Рекурсивно собирает {@code sealed}-интерфейсы, которые реализует класс или интерфейс маршрута.
     */
    private void collectSealedInterfaces(Class<?> routeType, Set<Class<?>> collected) {
        for (Class<?> interfaceType : routeType.getInterfaces()) {
            if (!NavRoute.class.isAssignableFrom(interfaceType)) {
                continue;
            }

            if (interfaceType.isSealed()) {
                collected.add(interfaceType);
            }
            collectSealedInterfaces(interfaceType, collected);
        }
    }

    /**
     * Рекурсивно обходит {@code sealed}-иерархию и проверяет наличие записи в реестре для каждого конечного класса.
     *
     * @throws IllegalStateException если для конечного маршрута отсутствует {@link NavEntry}
     */
    private void validateSealedLeaves(Class<?> sealedType, Set<Class<? extends NavRoute>> routeClasses) {
        Class<?>[] permittedSubclasses = sealedType.getPermittedSubclasses();
        if (permittedSubclasses == null) {
            return;
        }

        for (Class<?> permittedSubclass : permittedSubclasses) {
            if (permittedSubclass.isSealed()) {
                validateSealedLeaves(permittedSubclass, routeClasses);
            } else if (!routeClasses.contains(permittedSubclass)) {
                throw new IllegalStateException(
                        "[NavHost] NavEntry is missing for sealed route: " + permittedSubclass.getName()
                );
            }
        }
    }
}
