package by.gdev.navigationfx;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Контейнер навигации одного уровня: реестр маршрутов, показ одного активного
 * {@link Node}, история для {@link NavController#navigateBack()}.
 * <p>
 * Хост — сам узел: наследник {@link StackPane}, который передают в
 * {@link javafx.scene.Scene} или вкладывают в другой узел. Экраны создаются лениво
 * через {@link NavEntry#nodeFactory()} и переиспользуются: узел один на значение
 * маршрута, а не на его класс — равные маршруты это тот же экран.
 * <p>
 * История — множество различных {@link NavRoute}, а не список посещений: повторный
 * вход на маршрут с равными данными её не удлиняет. Ровно то же равенство решает и
 * переиспользование узла, поэтому режим истории выбирает класс маршрута:
 * {@code record} из неизменяемых компонентов — «тот же экран», класс без
 * {@code equals} по значениям — «новое посещение» на каждый вход.
 * <p>
 * Реестр проверяется на полноту при сборке графа: если маршруты уровня объединены в
 * {@code sealed}-иерархию, отсутствие записи для одного из его экранов — это
 * {@link IllegalStateException} в конструкторе, а не первый вход пользователя.
 * <p>
 * Хост — единственный владелец {@code visible} и {@code managed} показанного узла:
 * {@link #navigateTo} включает их на входе и снимает с предыдущего узла, сам узел из
 * контейнера не удаляется. Экран, которому нужно управлять видимостью своего
 * содержимого, обязан быть контейнером, а не этим содержимым, иначе хост перезапишет
 * его состояние при следующем входе на маршрут.
 */
public class NavHost extends StackPane {

    /** Реестр «класс маршрута → его запись». */
    private final Map<Class<? extends NavRoute>, NavEntry<?>> navRegistry = new HashMap<>();

    /**
     * История различных маршрутов вместе с их данными: шаг назад восстанавливает не
     * только экран, но и значения, с которыми на него входили.
     *
     * <p>Это {@link LinkedHashSet}, а не список: повторный вход с равными данными не
     * удлиняет историю, а {@code addLast} переносит уже присутствующий маршрут в
     * конец — поэтому последний элемент всегда равен показанному сейчас.
     */
    private final LinkedHashSet<NavRoute> backStack = new LinkedHashSet<>();

    /**
     * Созданные узлы: «значение маршрута → его {@link Node}».
     *
     * <p>Ключ — сам маршрут, поэтому равенство класса маршрута решает и переиспользование
     * узла, и состав истории: у двух записей с равными значениями один узел, у разных
     * значений — разные узлы, и каждый сохраняет своё состояние.
     */
    private final Map<NavRoute, Node> nodeCache = new HashMap<>();

    /** Узел, показанный сейчас; нужен, чтобы снять его видимость при переходе. */
    private Node currentNode = null;

    /**
     * Регистрирует записи, проверяет реестр и сразу открывает {@code startPage}.
     * Привязывает к себе {@code navController}, поэтому публичный вход в хост —
     * только через {@link #create}.
     *
     * @param startPage      маршрут, который открывается вместе с хостом
     * @param navController  фасад, которому этот хост начинает принадлежать
     * @param navEntryArray  записи уровня; стартовый маршрут должен быть среди них
     * @throws IllegalArgumentException если запись {@code null}, если два объявления
     *                                  смотрят на один класс маршрута или если для
     *                                  {@code startPage} записи нет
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

            if (navRegistry.putIfAbsent(navEntry.routeClass(), navEntry) != null) {
                throw new IllegalArgumentException(
                        "[NavHost] Duplicate NavEntry for route: " + navEntry.routeClass().getName()
                );
            }
        }

        validateSealedCoverage();

        navigateTo(startPage);
    }

    /**
     * Проверяет реестр на полноту ещё до первого перехода: если маршруты уровня
     * объединены в {@code sealed}-иерархию, для каждого её конечного экрана должна
     * найтись запись.
     *
     * <p>Без этого экрана не хватает молча — ошибка всплывает при первом входе на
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

    /**
     * Создаёт хост и сразу выполняет переход на {@code startPage}.
     *
     * <p>Стартовый маршрут называют явно: из одной записи реестра его экземпляр не
     * восстановить — у маршрута есть данные, а не только тип.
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
     * Показывает узел маршрута: берёт уже созданный этим значением (узел один на
     * значение маршрута) либо создаёт его через {@link NavEntry#nodeFactory()},
     * передавая маршрут фабрике; скрывает предыдущий узел и обновляет историю:
     * маршрут оказывается в её конце — как новый, так и уже присутствовавший, который
     * для этого переносится.
     *
     * <p>Запись ищется по фактическому классу маршрута, поэтому переход на маршрут
     * чужого уровня — та же ошибка, что и на незарегистрированный экран.
     *
     * @param navRoute значение маршрута вместе с его данными
     * @throws IllegalArgumentException если в реестре нет записи для этого класса
     */
    protected void navigateTo(NavRoute navRoute) {
        NavEntry<?> navEntry = navRegistry.get(navRoute.getClass());
        if (navEntry == null) {
            throw new IllegalArgumentException(
                    "[NavHost] call not exists page route: " + navRoute.getClass().getName()
            );
        }

        Node toFrontNode = nodeCache.get(navRoute);
        if (toFrontNode == null) {
            toFrontNode = createNode(navEntry, navRoute);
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
     * Создаёт узел маршрута его фабрикой и запоминает под этим значением.
     *
     * <p>Приведение типа безопасно: {@code navEntry} найдена в реестре по
     * {@code navRoute.getClass()}, то есть её {@code routeClass} — тот же класс.
     */
    @SuppressWarnings("unchecked")
    private Node createNode(NavEntry<?> navEntry, NavRoute navRoute) {
        Node newNode = ((NavEntry<NavRoute>) navEntry).nodeFactory().apply(navRoute);
        nodeCache.put(navRoute, newNode);
        getChildren().add(newNode);
        return newNode;
    }

    /**
     * Шаг назад: снимает текущий маршрут и следующий за ним, затем открывает
     * следующий — вместе с его данными, потому что в истории лежат целые
     * {@link NavRoute}. Открытие возвращает снятый маршрут в конец истории, так что
     * стек становится короче ровно на одну запись.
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

    /** Маршрут, открытый сейчас, — вместе с его данными. */
    protected NavRoute getCurrentRoute() {
        return backStack.getLast();
    }
}
