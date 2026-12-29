package by.gdev.navigationfx.demo;

import by.gdev.navigationfx.navigation.NavRoute;

/**
 * Маршруты одного уровня навигации в примере: стартовый экран, экран с параметром и экран без кэша.
 *
 * <p>Общий {@code sealed}-предок обязателен: по нему {@link by.gdev.navigationfx.navigation.NavHost}
 * при создании проверяет полноту реестра. Забытое правило для {@code Home}, {@code Details} или
 * {@code Uncached} становится ошибкой конструктора, а не пустым экраном по нажатию кнопки.
 *
 * <p><b>Один экземпляр маршрута — один визит на экран.</b> {@code NavHost} хранит узлы по ссылке на объект,
 * поэтому «Открыть следующий Details» создаёт новый {@code Details} с тем же {@code text}: шаги истории
 * получают независимые экраны со своими полями ввода.
 *
 * @see Section уровень навигации, который показывает эти маршруты
 */
sealed interface SectionRoute extends NavRoute {

    /** Стартовый экран раздела: поле для параметра перехода и кнопки входа вглубь. */
    record Home() implements SectionRoute { }

    /**
     * Экран с параметром и включённым кэшем.
     *
     * @param text  параметр, переданный при переходе со стартового экрана
     * @param depth порядковый номер шага: один и тот же {@code text} на разных шагах — разные экраны
     */
    record Details(String text, int depth) implements SectionRoute { }

    /** Экран с отключённым кэшем: создаётся заново при каждом показе. */
    record Uncached() implements SectionRoute { }
}
