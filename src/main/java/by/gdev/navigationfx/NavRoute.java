package by.gdev.navigationfx;

/**
 * Целевой маршрут: ключ реестра и необязательные аргументы.
 *
 * @param key  ключ {@link NavHost.NavEntry} в реестре хоста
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
