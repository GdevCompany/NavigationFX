/**
 * Библиотека декларативной навигации для JavaFX.
 *
 * <p>Модуль экспортирует единственный пакет {@code by.gdev.navigationfx.navigation},
 * в котором находится всё публичное API библиотеки. Готовых экранов и классов приложения здесь нет.
 */
module by.gdev.navigationfx {
    requires javafx.controls;

    exports by.gdev.navigationfx.navigation;
}
