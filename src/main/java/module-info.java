/**
 * Библиотека навигации для JavaFX.
 *
 * <p>Наружу открыт только пакет {@code navigation}: механика уровня целиком.
 * Приложений и экранов в модуле нет — тестовые экраны живут в тестовых классах.
 */
module by.gdev.navigationfx {
    requires javafx.controls;

    exports by.gdev.navigationfx.navigation;
}
