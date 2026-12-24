package by.gdev.navigationfx;

/**
 * Целевой маршрут: ключ реестра и необязательные аргументы.
 *
 * <p>Тип {@code args} должен совпадать с типом, объявленным записью этого ключа
 * ({@link NavEntry#argsClass()}); несовпадение отсекает {@link NavHost} до показа
 * экрана.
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
