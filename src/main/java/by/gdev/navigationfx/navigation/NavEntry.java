package by.gdev.navigationfx.navigation;

import javafx.scene.Node;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.function.Function;

/**
 * Запись реестра навигации, связывающая конкретный класс маршрута с фабрикой создания его {@link Node}.
 *
 * <p>Экземпляр создаётся как <b>анонимный подкласс</b> с обязательным указанием типа маршрута и фигурными
 * скобками в конце (из метаданных подкласса библиотека извлекает {@link #routeClass()}):
 * <pre>{@code
 * new NavEntry<MainRoute.Greeting>(route -> new GreetingScreen(route.name())) { }
 * }</pre>
 *
 * <p>Фабрика вызывается один раз для каждого нового экземпляра маршрута: экран получает свои параметры
 * через конструктор. Пока маршрут находится в истории, {@link NavHost} кэширует созданный узел и при
 * возврате назад отображает его с сохранённым состоянием. Чтобы отключать кэш и пересоздавать экран при
 * каждом показе, используйте конструктор {@code new NavEntry<HeavyRoute>(false, …) { }}.
 *
 * @param <R> тип маршрута, за который отвечает эта запись
 */
public abstract class NavEntry<R extends NavRoute> {

    /** Фабрика создания узла; вызывается один раз для экземпляра маршрута. */
    private final Function<R, Node> nodeFactory;

    /**
     * Класс маршрута, привязанный к этой записи. Определяется один раз в
     * {@link #resolveRouteClass()} и используется как ключ в реестре {@link NavHost}.
     */
    private final Class<R> routeClass;

    /**
     * Флаг кэширования узла в {@link NavHost}.
     *
     * <p>{@code true} — узел сохраняется в памяти, пока маршрут лежит в истории, и восстанавливается при
     * возврате назад. {@code false} — узел создаётся заново при каждом показе (подходит для тяжёлых
     * экранов с видео или большими таблицами, которым не нужно сохранять состояние).
     */
    private final boolean cacheable;

    /**
     * Создаёт запись реестра с включённым кэшированием узла и определяет класс маршрута из объявления подкласса.
     *
     * @param nodeFactory функция создания UI-узла по объекту маршрута
     * @throws IllegalArgumentException если подкласс создан не как анонимный класс с конкретным типом маршрута
     *                                  (например, использован обобщённый подкласс {@code class MyEntry<T> extends NavEntry<T>})
     */
    protected NavEntry(
            Function<R, Node> nodeFactory
    ) {
        this(true, nodeFactory);
    }

    /**
     * Создаёт запись реестра с указанным режимом кэширования и определяет класс маршрута из объявления подкласса.
     *
     * @param cacheable   {@code true} для сохранения узла в кэше истории; {@code false} для пересоздания при каждом показе
     * @param nodeFactory функция создания UI-узла по объекту маршрута
     * @throws IllegalArgumentException если подкласс создан не как анонимный класс с конкретным типом маршрута
     */
    protected NavEntry(
            boolean cacheable,
            Function<R, Node> nodeFactory
    ) {
        this.nodeFactory = nodeFactory;
        this.routeClass = resolveRouteClass();
        this.cacheable = cacheable;
    }

    /**
     * Извлекает {@code Class<R>} из обобщённого параметра анонимного подкласса.
     *
     * <p><b>Важно:</b> не используйте оператор алмаза ({@code new NavEntry<>(...) { }}). Такой код
     * скомпилируется, но тип маршрута возьмётся не из ваших намерений, а из контекста вывода (замерено):
     * в обычной форме — граница параметра {@code NavRoute}, а в varargs-вызове {@link NavHost} рядом с
     * другой записью — класс соседнего маршрута. В первом случае {@link NavHost} не найдёт запись при
     * переходе, во втором — зарегистрирует дубликат чужого маршрута. Отличить алмаз от явного указания
     * типа в рантайме невозможно, поэтому класс маршрута пишут явно.
     *
     * @return класс маршрута, привязанный к этой записи
     * @throws IllegalArgumentException если параметр типа не является конкретным классом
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
     * Возвращает класс маршрута, используемый как ключ в реестре {@link NavHost}.
     */
    Class<R> routeClass() {
        return routeClass;
    }

    /**
     * Возвращает фабрику создания UI-узла для маршрута.
     */
    Function<R, Node> nodeFactory() {
        return nodeFactory;
    }

    /**
     * Возвращает {@code true}, если созданный узел должен кэшироваться в {@link NavHost},
     * пока маршрут находится в истории.
     */
    boolean isCacheable() {
        return cacheable;
    }
}
