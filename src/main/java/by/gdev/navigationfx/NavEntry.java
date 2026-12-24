package by.gdev.navigationfx;

import javafx.scene.Node;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.function.Supplier;

/**
 * Запись реестра: объявление «этот ключ здесь живёт» — ключ, ленивая фабрика
 * {@link Node} и тип аргументов, которые этот ключ принимает.
 *
 * <p>Создаётся <b>анонимным подклассом</b> с явным параметром типа — фигурные
 * скобки в конце обязательны, именно из них читается {@link #argsClass()}:
 * <pre>{@code
 * new NavEntry<Greeting>("greeting", () -> new GreetingScreen()) { }
 * }</pre>
 *
 * <p>Экран без данных объявляется {@code NavEntry<NavArgs>} — базовый тип
 * принимает и {@link NavArgs#NONE}.
 *
 * @param <R> тип аргументов перехода на этот ключ
 */
public abstract class NavEntry<R extends NavArgs> {

    /** Стабильный идентификатор страницы в реестре и в {@code userData} узла. */
    private final String key;

    /** Создание узла; вызывается один раз на ключ. */
    private final Supplier<Node> nodeSupplier;

    /**
     * Тип аргументов, которые принимает этот ключ; определён один раз в
     * {@link #resolveArgsClass()}.
     */
    private final Class<R> argsClass;

    /**
     * Запоминает ключ и фабрику, извлекает тип аргументов из объявления подкласса.
     *
     * @param key          идентификатор страницы; {@code null} отсекает {@link NavHost}
     * @param nodeSupplier создание узла перехода
     * @throws IllegalArgumentException если параметр типа — переменная, а не класс
     *                                  (обобщённый подкласс вроде
     *                                  {@code class MyEntry<T extends NavArgs> extends NavEntry<T>})
     */
    protected NavEntry(
            String key,
            Supplier<Node> nodeSupplier
    ) {
        this.key = key;
        this.nodeSupplier = nodeSupplier;
        this.argsClass = resolveArgsClass();
    }

    /**
     * Читает {@code Class<R>} из обобщённого параметра подкласса.
     *
     * <p>Аргумент типа сохраняется в метаданных класса, поэтому подкласс с явным
     * {@code <Greeting>} даёт его напрямую.
     *
     * <p><b>Ловушка:</b> форма с алмазом ({@code new NavEntry<>(...) { }})
     * компилируется, но конкретного типа не несёт — {@code javac} подставляет туда
     * границу параметра, и запись молча становится {@code NavEntry<NavArgs>}, то
     * есть принимает любые аргументы. Отличить её от намеренного
     * {@code NavEntry<NavArgs>} нельзя, поэтому параметр типа пишут явно —
     * исключение ниже эту форму не ловит.
     *
     * @return класс аргументов этого ключа
     * @throws IllegalArgumentException если подкласс сам обобщён и параметр оказался
     *                                  переменной типа ({@code class MyEntry<T extends
     *                                  NavArgs> extends NavEntry<T>}), а не классом
     */
    @SuppressWarnings("unchecked")
    private Class<R> resolveArgsClass() {
        Type superclass = getClass().getGenericSuperclass();
        if (!(superclass instanceof ParameterizedType parameterized)) {
            throw new IllegalArgumentException(
                    "[NavEntry] must declare its args type as an anonymous subclass:"
                            + " new NavEntry<MyArgs>(key, nodeSupplier) { }"
            );
        }

        Type actualType = parameterized.getActualTypeArguments()[0];
        if (actualType instanceof Class<?> argsClass) {
            return (Class<R>) argsClass;
        }

        throw new IllegalArgumentException(
                "[NavEntry] args type must be a concrete class, but it is: " + actualType
        );
    }

    /** Ключ маршрута в реестре хоста. */
    public String key() {
        return key;
    }

    /** Фабрика узла перехода. */
    public Supplier<Node> nodeSupplier() {
        return nodeSupplier;
    }

    /**
     * Тип аргументов, которые допускает переход на этот ключ. Нужен
     * {@link NavHost}: несовпадение отсекается до показа узла, поэтому переходу с
     * чужими данными не достаются ни экран, ни шаг истории.
     *
     * <p>Переход без данных ({@link NavArgs#NONE}) проходит только у записи,
     * объявленной как {@code NavEntry<NavArgs>}: класс {@code NONE} не является
     * ничьим типом аргументов.
     */
    Class<R> argsClass() {
        return argsClass;
    }
}
