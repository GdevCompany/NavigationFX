/**
 * Библиотека декларативной навигации для JavaFX.
 *
 * <p>Модуль экспортирует только пакет {@code by.gdev.navigationfx.navigation},
 * содержащий всё публичное API библиотеки. Приложений и готовых экранов в модуле нет.
 */
module by.gdev.navigationfx {
    requires javafx.controls;

    exports by.gdev.navigationfx.navigation;
}
