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
 * Контейнер одного уровня навигации: показывает UI-узел последнего маршрута из истории.
 * <p>
 * История переходов ({@link ObservableList}) создаётся и хранится в вашем приложении, а в {@code NavHost}
 * передаётся как источник данных. У библиотеки нет отдельных методов вроде {@code navigate()} или {@code pop()}:
 * вы управляете навигацией напрямую через список ({@code addLast}, {@code removeLast}, {@code setAll} и т. д.).
 * <p>
 * Экраны создаются только в момент показа (лениво) через {@link NavEntry#nodeFactory()} и сохраняются в кэше,
 * пока их маршрут лежит в истории. Кэш привязан к <b>ссылке на конкретный объект</b> маршрута, а не к его классу
 * или {@code equals()}:
 * <ul>
 *     <li>Два разных объекта с одинаковыми значениями полей — это два независимых экрана со своим состоянием.</li>
 *     <li>Один и тот же объект, добавленный в список дважды, ссылается на один и тот же экземпляр экрана.</li>
 * </ul>
 * <p>
 * Как только маршрут удаляется из истории, его узел удаляется из кэша. Для записей с отключённым кэшем
 * ({@code new NavEntry<HeavyRoute>(false, …) { }}) узел создаётся заново при каждом показе.
 * <p>
 * Список {@link #getChildren()} принадлежит {@code NavHost}: при каждом изменении истории в нём оказывается
 * ровно один узел — показанный экран ({@code getChildren().setAll(top)}). Свойства {@code visible} и
 * {@code managed} отображаемого экрана класс не меняет.
 * <p>
 * Не изменяйте {@code getChildren()} напрямую. Чужое добавление или удаление узла держится до той правки
 * истории, после которой верхний маршрут сменился на другой объект: добавленный узел исчезнет, а удалённый
 * не вернётся, пока вершина списка не изменится.
 * <p>
 * При создании {@code NavHost} сразу проверяет корректность конфигурации (принцип fail-fast). Маршруты уровня
 * объединяются в один {@code sealed interface}; без общего {@code sealed}-предка конструктор выбрасывает
 * {@link IllegalStateException}. Если для какого-то экрана {@link NavEntry} не передан, конструктор
 * тоже падает сразу, а не при нажатии кнопки пользователем. Уровень с открытой иерархией создаётся
 * конструктором {@link #NavHost(boolean, ObservableList, NavEntry[])} с параметром {@code sealedRoutesRequired = false}.
 *
 * @param <R> базовый тип маршрутов этого уровня навигации
 */
public class NavHost<R extends NavRoute> extends StackPane {

    /** Реестр соответствий «класс маршрута → правило создания экрана». */
    private final Map<Class<? extends NavRoute>, NavEntry<?>> navRegistry = new HashMap<>();

    /** Список истории навигации; принадлежит приложению, {@code NavHost} только подписывается на его изменения. */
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
     * Регистрирует правила экранов, проверяет их полноту, подписывается на историю
     * и сразу отображает её последний элемент.
     *
     * <p>Требует {@code sealed}-иерархию маршрутов уровня: если у зарегистрированных
     * классов нет общего {@code sealed}-предка, полноту реестра проверить невозможно, и это
     * считается ошибкой создания {@code NavHost}. Уровень с открытой иерархией создаётся
     * конструктором {@link #NavHost(boolean, ObservableList, NavEntry[])}.
     *
     * @param backStack     список истории переходов (первый элемент — стартовый экран, последний — текущий)
     * @param navEntryArray правила создания экранов для всех маршрутов этого уровня
     * @throws IllegalArgumentException если передана {@code null}-запись, обнаружены дубликаты для одного класса
     *                                  маршрута или в стартовой истории есть незарегистрированный маршрут
     * @throws IllegalStateException    если у маршрутов уровня нет общего {@code sealed}-предка
     *                                  или в {@code sealed}-иерархии есть экран, для которого не передан {@link NavEntry}
     */
    @SafeVarargs
    public NavHost(
            ObservableList<? extends R> backStack,
            NavEntry<? extends R>... navEntryArray
    ) {
        this(true, backStack, navEntryArray);
    }

    /**
     * Создаёт {@code NavHost} с выбором строгости проверки {@code sealed}-иерархии.
     *
     * @param sealedRoutesRequired     {@code true} — отсутствие общего {@code sealed}-предка
     *                                 у маршрутов уровня считается ошибкой; {@code false} —
     *                                 открытая иерархия разрешена, и полнота реестра
     *                                 проверяется только если {@code sealed}-предок всё же есть
     * @param backStack                список истории переходов (первый элемент — стартовый
     *                                 экран, последний — текущий)
     * @param navEntryArray            правила создания экранов для всех маршрутов этого уровня
     * @throws IllegalArgumentException если передана {@code null}-запись, обнаружены дубликаты для одного класса
     *                                  маршрута или в стартовой истории есть незарегистрированный маршрут
     * @throws IllegalStateException    если требуется {@code sealed}-иерархия, а общего предка у
     *                                  маршрутов нет, либо если в {@code sealed}-иерархии есть экран
     *                                  без {@link NavEntry}
     */
    @SafeVarargs
    public NavHost(
            boolean sealedRoutesRequired,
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

        validateSealedCoverage(sealedRoutesRequired);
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
     * Создаёт UI-узел с помощью функции из записи реестра.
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
     * <p>Пустой реестр не проверяется: {@code sealed}-предка искать не у чего, а незарегистрированный
     * маршрут в стартовой истории заметит {@link #validateHistory()}.
     *
     * @param sealedRoutesRequired {@code false} — открытая иерархия разрешена, проверка полноты
     *                             выполняется только при наличии общего {@code sealed}-предка
     * @throws IllegalStateException если общего {@code sealed}-предка нет, а строгость требовалась,
     *                               либо если один из экранов {@code sealed}-иерархии забыли зарегистрировать
     */
    private void validateSealedCoverage(boolean sealedRoutesRequired) {
        if (navRegistry.isEmpty()) {
            return;
        }

        Optional<Class<?>> sealedRoot = findCommonSealedRoot(navRegistry.keySet());

        if (sealedRoot.isEmpty()) {
            if (sealedRoutesRequired) {
                throw new IllegalStateException(
                        "[NavHost] routes of this level have no common sealed supertype (registered: "
                                + navRegistry.keySet().stream().map(Class::getName).sorted().toList()
                                + "), so a missing NavEntry can only be found while showing a screen."
                                + " Declare the level's routes inside one"
                                + " sealed interface (sealed interface RootRoute extends NavRoute)"
                                + " or pass sealedRoutesRequired = false for an open route hierarchy"
                );
            }
            return;
        }

        validateSealedLeaves(sealedRoot.get(), navRegistry.keySet());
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
