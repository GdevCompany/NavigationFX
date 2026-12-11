package by.gdev.navigationfx;

/**
 * Публичный API навигации для ViewModel и модулей DI.
 * Экземпляр связывается с {@link NavHost} при создании хоста ({@link NavHost#create}).
 */
public class NavController {

    /** Хост, чей {@code Pane} этот контроллер переключает; задаётся при создании хоста. */
    private NavHost navHost;

    /**
     * Запоминает хост. Вызывается конструктором {@link NavHost}: наружу этот
     * способ связывания не отдаётся, чтобы контроллер нельзя было применить без
     * контейнера.
     *
     * @param navHost контейнер, который начинает управляться этим контроллером
     */
    protected void setNavHost(NavHost navHost) {
        this.navHost = navHost;
    }

    /** Открыть маршрут вместе с его аргументами. */
    public void navigateTo(NavHost.NavRoute navRoute) {
        navHost.navigateTo(navRoute);
    }

    /**
     * Один шаг назад по истории хоста: показывает предыдущий маршрут с его
     * аргументами.
     */
    public void navigateBack() {
        navHost.navigateBack();
    }

    /** Ключ маршрута, открытого сейчас. */
    public String getCurrentNavEntryKey() {
        return navHost.getCurrentNavEntryKey();
    }
}