package by.gdev.navigationfx;

import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Рендерер одного уровня навигации: показывает узел последнего маршрута истории.
 * <p>
 * История — <b>ваш</b> список: {@link ObservableList} передаётся в конструктор и
 * остаётся в приложении. {@code addLast} открывает экран, {@code removeLast} —
 * закрывает; отдельных методов навигации и контроллера нет, навигация — это
 * мутация списка.
 * <p>
 * Экраны создаются лениво через {@link NavEntry#nodeFactory()} и переиспользуются,
 * пока их маршрут лежит в истории: узел один на <b>экземпляр</b> маршрута, а не на
 * его класс. Поэтому один и тот же объект, добавленный в историю дважды, — это один
 * экран, а два равных по значениям объекта — два экрана со своим состоянием.
 * <p>
 * Показан узел единственный ({@link #getChildren() getChildren().setAll(top)}):
 * {@code visible} и {@code managed} хост не трогает и распоряжается тем, что
 * показывает, только составом списка.
 * <p>
 * Реестр проверяется на полноту при сборке графа: если маршруты уровня объединены в
 * {@code sealed}-иерархию, отсутствие записи для одного из его экранов — это
 * {@link IllegalStateException} в конструкторе, а не первый вход пользователя.
 *
 * @param <R> общий тип маршрутов этого уровня
 */
public class NavHost<R extends NavRoute> extends StackPane {

    /** Реестр «класс маршрута → его запись». */
    private final Map<Class<? extends NavRoute>, NavEntry<?>> navRegistry = new HashMap<>();

    /** История уровня; принадлежит приложению, здесь только читается. */
    private final ObservableList<? extends R> backStack;

    /**
     * Созданные узлы: «экземпляр маршрута в истории → его {@link Node}».
     *
     * <p>{@link IdentityHashMap}, а не обычный {@code Map}: сравнивать нужно именно
     * ссылки, иначе два равных по значениям маршрута (две формы мастера, две вкладки
     * одного профиля) покажут один экран с состоянием последнего входа.
     */
    private final IdentityHashMap<R, Node> nodeCache = new IdentityHashMap<>();

    /** Слушатель истории; нужен, чтобы перерисоваться на любую мутацию списка. */
    private final InvalidationListener backStackListener = _ -> render();

    /**
     * Строит реестр, проверяет его на полноту, подписывается на историю и сразу
     * показывает её последний элемент.
     *
     * @param backStack     история уровня; её последний элемент — показанный экран,
     *                      а первый — стартовый
     * @param navEntryArray записи уровня; по одному классу маршрута — одна запись
     * @throws IllegalArgumentException если запись {@code null}, если два объявления
     *                                  смотрят на один класс маршрута или если в
     *                                  истории уже лежит маршрут без записи
     * @throws IllegalStateException    если {@code sealed}-иерархия уровня осталась
     *                                  с экраном без записи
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
     * Отписывается от истории.
     *
     * <p>Уровень живёт столько же, сколько его история, поэтому обычно это не нужно;
     * вызывать стоит, если рендерер выбрасывают из графа, а список оставляют.
     */
    public void dispose() {
        backStack.removeListener(backStackListener);
    }

    /**
     * Показывает последний маршрут истории: берёт узел этого экземпляра либо создаёт
     * его фабрикой записи, передавая маршрут.
     *
     * @throws IllegalArgumentException если для класса верхнего маршрута нет записи
     */
    private void render() {
        if (backStack.isEmpty()) {
            getChildren().clear();
            return;
        }

        R topRoute = Objects.requireNonNull(backStack.getLast(), "[NavHost] route in backStack is null");
        Node topNode = nodeCache.get(topRoute);
        if (topNode == null) {
            topNode = createNode(topRoute);
        }

        getChildren().setAll(topNode);
    }

    /**
     * Создаёт узел маршрута его записью и запоминает по ссылке на маршрут.
     *
     * <p>Приведение типа безопасно: запись найдена в реестре по
     * {@code navRoute.getClass()}, то есть её класс маршрута — тот же самый.
     */
    @SuppressWarnings("unchecked")
    private Node createNode(R navRoute) {
        NavEntry<?> navEntry = navRegistry.get(navRoute.getClass());
        if (navEntry == null) {
            throw new IllegalArgumentException(
                    "[NavHost] call not exists page route: " + navRoute.getClass().getName()
            );
        }

        Node newNode = ((NavEntry<R>) navEntry).nodeFactory().apply(navRoute);
        nodeCache.put(navRoute, newNode);
        return newNode;
    }

    /**
     * Проверяет при сборке, что каждый маршрут, который уже лежит в истории, имеет
     * запись реестра: пустой список на экране — ошибка сборки графа, а не состояние,
     * из которого уровня не выбраться.
     *
     * @throws IllegalArgumentException если в начальной истории есть маршрут без записи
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
     * Проверяет реестр на полноту ещё до показа: если маршруты уровня объединены в
     * {@code sealed}-иерархию, для каждого её конечного экрана должна найтись запись.
     *
     * <p>Без этого экран не хватает молча — ошибка всплывает при первом входе на
     * забытый маршрут. С {@code sealed} список экранов известен из
     * {@link Class#getPermittedSubclasses()}, поэтому забытая запись — ошибка сборки
     * графа, а не ранний клик пользователя.
     *
     * @throws IllegalStateException если для какого-то конечного маршрута
     *                               {@code sealed}-иерархии записи нет
     */
    private void validateSealedCoverage() {
        findCommonSealedRoot(navRegistry.keySet())
                .ifPresent(sealedRoot -> validateSealedLeaves(sealedRoot, navRegistry.keySet()));
    }

    /**
     * Находит ближайший общий {@code sealed}-предок зарегистрированных маршрутов.
     *
     * <p>Для каждого класса собираются его {@code sealed}-предки от частного к общему,
     * после чего берётся пересечение: первым в нём окажется самый близкий общий уровень.
     * Он и проверяется, чтобы вложенный граф не тянул за собой экраны чужого уровня.
     *
     * @param routeClasses классы маршрутов, для которых в реестре есть записи
     * @return ближайший общий {@code sealed}-предок или {@link Optional#empty()}, если
     *         маршруты реализуют {@link NavRoute} напрямую и общей {@code sealed}-ветки нет
     */
    private Optional<Class<?>> findCommonSealedRoot(Set<Class<? extends NavRoute>> routeClasses) {
        Set<Class<?>> commonSealedAncestors = null;

        for (Class<? extends NavRoute> routeClass : routeClasses) {
            Set<Class<?>> sealedAncestors = collectSealedAncestors(routeClass);
            if (commonSealedAncestors == null) {
                // LinkedHashSet держит порядок «от частного к общему», поэтому первый
                // элемент пересечения — и есть ближайший общий уровень.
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
     * Собирает {@code sealed}-предки маршрута: superclass-ы в границах
     * {@link NavRoute} и рекурсивно реализованные интерфейсы той же ветки.
     *
     * <p>Сторонние интерфейсы (вроде {@link java.io.Serializable}) не смотрятся: они
     * к навигации отношения не имеют. Цикл по superclass-ам нужен для маршрутов-классов
     * с {@code sealed}-базой; у {@code record}-маршрутов непосредственный предок —
     * {@code java.lang.Record}, так что там работает только обход интерфейсов.
     *
     * @param routeClass класс маршрута
     * @return упорядоченное множество {@code sealed}-типов от ближайшего к дальнему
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
     * Рекурсивно добавляет {@code sealed}-интерфейсы, которые реализует тип маршрута.
     *
     * @param routeType проверяемый класс или интерфейс маршрута
     * @param collected множество, куда добавляются найденные {@code sealed}-типы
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
     * Спускается по {@code sealed}-дереву и требует запись на каждый его лист.
     *
     * @param sealedType   проверяемый {@code sealed}-тип — корневой или промежуточный
     * @param routeClasses классы маршрутов, для которых записи уже есть в реестре
     * @throws IllegalStateException если конечный маршрут уровня остался без записи
     */
    private void validateSealedLeaves(Class<?> sealedType, Set<Class<? extends NavRoute>> routeClasses) {
        Class<?>[] permittedSubclasses = sealedType.getPermittedSubclasses();
        if (permittedSubclasses == null) {
            return;
        }

        for (Class<?> permittedSubclass : permittedSubclasses) {
            if (permittedSubclass.isSealed()) {
                // Промежуточный уровень экраном не является — проверяем его листья.
                validateSealedLeaves(permittedSubclass, routeClasses);
            } else if (!routeClasses.contains(permittedSubclass)) {
                throw new IllegalStateException(
                        "[NavHost] NavEntry is missing for sealed route: " + permittedSubclass.getName()
                );
            }
        }
    }
}
