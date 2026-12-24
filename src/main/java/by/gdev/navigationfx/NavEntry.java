package by.gdev.navigationfx;

import javafx.scene.Node;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.function.Function;

/**
 * Запись реестра: объявление «маршрут этого типа здесь живёт» — класс маршрута и
 * фабрика его {@link Node}.
 *
 * <p>Создаётся <b>анонимным подклассом</b> с явным параметром типа — фигурные
 * скобки в конце обязательны, именно из них читается {@link #routeClass()}:
 * <pre>{@code
 * new NavEntry<MainRoute.Greeting>(route -> new GreetingScreen(route.name())) { }
 * }</pre>
 *
 * <p>Фабрика вызывается один раз на экземпляр маршрута: экран получает свои данные
 * через конструктор, а не отдельным методом, поэтому повторный показ того же визита
 * — это тот же узел с его состоянием.
 *
 * @param <R> тип маршрута, для которого работает эта запись
 */
public abstract class NavEntry<R extends NavRoute> {

    /** Создание узла; вызывается один раз на экземпляр маршрута. */
    private final Function<R, Node> nodeFactory;

    /**
     * Класс маршрута, за который отвечает запись; определён один раз в
     * {@link #resolveRouteClass()} и служит ключом реестра.
     */
    private final Class<R> routeClass;

    /**
     * Запоминает фабрику и извлекает класс маршрута из объявления подкласса.
     *
     * @param nodeFactory создание узла перехода по его маршруту
     * @throws IllegalArgumentException если параметр типа — переменная, а не класс
     *                                  (обобщённый подкласс вроде
     *                                  {@code class MyEntry<T extends NavRoute> extends NavEntry<T>})
     */
    protected NavEntry(
            Function<R, Node> nodeFactory
    ) {
        this.nodeFactory = nodeFactory;
        this.routeClass = resolveRouteClass();
    }

    /**
     * Читает {@code Class<R>} из обобщённого параметра подкласса.
     *
     * <p>Аргумент типа сохраняется в метаданных класса, поэтому подкласс с явным
     * {@code <MainRoute.Greeting>} даёт его напрямую.
     *
     * <p><b>Ловушка:</b> форма с алмазом ({@code new NavEntry<>(...) { }})
     * компилируется, но конкретного типа маршрута не несёт — {@code javac}
     * подставляет туда границу параметра, {@code NavRoute}. Тогда запись
     * регистрируется на сам интерфейс-маркер, а переход на неё не находится никогда,
     * потому что ищется по фактическому классу маршрута. Отличить алмаз от намеренной
     * привязки к {@code NavRoute} нельзя, поэтому параметр пишут явно.
     *
     * @return класс маршрута этой записи
     * @throws IllegalArgumentException если параметр типа оказался переменной, а не
     *                                  классом
     */
    @SuppressWarnings("unchecked")
    private Class<R> resolveRouteClass() {
        Type superclass = getClass().getGenericSuperclass();
        if (!(superclass instanceof ParameterizedType parameterized)) {
            throw new IllegalArgumentException(
                    "[NavEntry] must declare its route type as an anonymous subclass:"
                            + " new NavEntry<MyRoute>(route -> node) { }"
            );
        }

        Type actualType = parameterized.getActualTypeArguments()[0];
        if (actualType instanceof Class<?> routeClass) {
            return (Class<R>) routeClass;
        }

        throw new IllegalArgumentException(
                "[NavEntry] route type must be a concrete class, but it is: " + actualType
        );
    }

    /**
     * Класс маршрута этой записи — ключ реестра {@link NavHost}. Нужен хосту, чтобы
     * отвергнуть дубликат на старте и найти запись при переходе.
     */
    Class<R> routeClass() {
        return routeClass;
    }

    /** Фабрика узла перехода; {@link NavHost} вызывает её один раз на экземпляр маршрута. */
    Function<R, Node> nodeFactory() {
        return nodeFactory;
    }
}
