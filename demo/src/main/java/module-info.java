/**
 * Запускаемый пример библиотеки NavigationFX.
 *
 * <p>Модуль содержит единственный пакет {@code by.gdev.navigationfx.demo} с классом приложения,
 * одним уровнем навигации и его маршрутами. Правил навигации здесь нет — они в модуле
 * {@code by.gdev.navigationfx}.
 */
module by.gdev.navigationfx.demo {
    requires by.gdev.navigationfx;
    requires javafx.controls;

    // Класс приложения создаётся рефлективно из javafx.graphics, поэтому пакет ему открыт.
    opens by.gdev.navigationfx.demo to javafx.graphics;
}
