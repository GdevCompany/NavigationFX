/**
 * Навигация уровня для JavaFX: список маршрутов принадлежит приложению, а
 * {@link by.gdev.navigationfx.navigation.NavHost} только показывает последний его
 * элемент.
 *
 * <h2>Как это работает</h2>
 * <ul>
 *   <li><b>Стек — ваш:</b> история уровня лежит в обычном
 *       {@link javafx.collections.ObservableList}. Открыть экран —
 *       {@code backStack.addLast(new MyRoute(...))}, закрыть —
 *       {@code backStack.removeLast()}, вернуться на старт —
 *       {@code backStack.setAll(new HomeRoute())}. Контроллера нет: навигация —
 *       это мутация списка.</li>
 *   <li><b>Маршрут — это адрес и данные:</b> каждый экран объявляют
 *       {@code record}, реализующий {@link by.gdev.navigationfx.navigation.NavRoute}
 *       (обычно через общий {@code sealed interface} уровня). Строковых ключей нет.</li>
 *   <li><b>Один визит — один новый экземпляр:</b> узел кэшируется по ссылке на
 *       маршрут, поэтому два равных по значениям объекта — два экрана с двумя
 *       состояниями, а одна и та же ссылка в двух позициях истории — один экран на
 *       два шага.</li>
 *   <li><b>Экран остаётся, пока его маршрут в списке:</b> возврат назад показывает
 *       тот же {@link javafx.scene.Node} с введёнными полями и прокруткой. Как только
 *       маршрут удалён из истории, узел забывается; для тяжёлых экранов кэш отключают
 *       ({@code new NavEntry<HeavyRoute>(false, …) { }}).</li>
 *   <li><b>Страховка на старте через {@code sealed}:</b> если маршруты уровня
 *       объединены в {@code sealed interface}, {@link NavHost} при сборке проверяет,
 *       что запись есть для каждого экрана, и падает с
 *       {@link IllegalStateException}, а не с пустым экраном при первом клике.</li>
 *   <li><b>Режим перехода выбирает вызов:</b> {@code addLast} записывает каждое
 *       посещение; {@code if (!backStack.contains(route)) …} даёт режим «один экран».
 *       Равенство маршрутов больше ни на что не влияет, поэтому его тип документируют
 *       рядом с переходом.</li>
 * </ul>
 *
 * <h2>Пример использования</h2>
 * <pre>{@code
 * sealed interface MainRoute extends NavRoute {
 *     record Home() implements MainRoute { }
 *     record Greeting(String name) implements MainRoute { }
 * }
 *
 * ObservableList<MainRoute> backStack = FXCollections.observableArrayList(new MainRoute.Home());
 *
 * NavHost<MainRoute> host = new NavHost<>(
 *         backStack,
 *         new NavEntry<MainRoute.Home>(route -> new HomeScreen(
 *                 name -> backStack.addLast(new MainRoute.Greeting(name)))) { },
 *         new NavEntry<MainRoute.Greeting>(route -> new GreetingScreen(
 *                 route.name(), () -> backStack.removeLast())) { }
 * );
 *
 * stage.setScene(new Scene(host, 320, 240));
 * }</pre>
 *
 * <p>Экраны не знают ни списка истории, ни {@code NavHost}: они получают действия
 * ({@code Runnable}, {@code Consumer}) в конструкторе, а связывает их с историей
 * сборка графа.
 */
package by.gdev.navigationfx.navigation;
