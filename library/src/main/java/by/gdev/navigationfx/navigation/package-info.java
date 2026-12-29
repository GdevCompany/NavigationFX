/**
 * Декларативная навигация для JavaFX: история маршрутов ({@link javafx.collections.ObservableList})
 * принадлежит приложению, а {@link by.gdev.navigationfx.navigation.NavHost} отображает экран
 * для её последнего элемента.
 *
 * <h2>Основные принципы</h2>
 * <ul>
 *   <li><b>Стек принадлежит приложению:</b> история переходов хранится в обычном
 *       {@link javafx.collections.ObservableList}. Чтобы открыть экран, вызовите
 *       {@code backStack.addLast(new MyRoute(...))}; чтобы вернуться назад —
 *       {@code backStack.removeLast()}; чтобы сбросить историю на старт —
 *       {@code backStack.setAll(new HomeRoute())}. Отдельного контроллера нет.</li>
 *   <li><b>Маршрут — это тип и параметры экрана:</b> каждый экран описывается неизменяемым
 *       {@code record}, реализующим {@link by.gdev.navigationfx.navigation.NavRoute}
 *       (обычно через общий {@code sealed interface} уровня).</li>
 *   <li><b>Один переход — один новый экземпляр маршрута:</b> {@link by.gdev.navigationfx.navigation.NavHost}
 *       кэширует созданные узлы по ссылке на объект маршрута. Два разных объекта с одинаковыми полями
 *       создадут два независимых экрана со своим состоянием, а одна и та же ссылка, добавленная в историю
 *       дважды, будет ссылаться на один экран.</li>
 *   <li><b>Автоматическое сохранение состояния:</b> пока маршрут находится в истории, при возврате назад
 *       отображается тот же самый {@link javafx.scene.Node} (введённый текст и прокрутка сохраняются).
 *       Когда маршрут удаляется из списка, его узел удаляется из кэша. Для тяжёлых экранов кэширование
 *       можно отключить ({@code new NavEntry<HeavyRoute>(false, …) { }}).</li>
 *   <li><b>Список детей принадлежит {@code NavHost}:</b> {@link by.gdev.navigationfx.navigation.NavHost} сам
 *       вызывает {@code getChildren().setAll(topNode)} при каждом изменении истории. Не добавляйте в
 *       {@code getChildren()} свои узлы и не удаляйте из него экраны: чужое изменение держится до следующей
 *       смены верхнего маршрута. Дополнительный слой поверх навигации размещайте в родительском контейнере.</li>
 *   <li><b>Проверка уровня при запуске (fail-fast):</b> маршруты уровня объединяются в один
 *       {@code sealed interface}. {@link by.gdev.navigationfx.navigation.NavHost} проверяет все реализации
 *       и выбрасывает {@link IllegalStateException}, если экран забыли зарегистрировать или если общего
 *       {@code sealed}-предка нет. Уровень с открытой иерархией собирается конструктором
 *       {@code new NavHost<>(false, backStack, …)} — в таком режиме полнота реестра не проверяется.</li>
 *   <li><b>Ошибки после создания {@code NavHost} видны только в консоли ошибок
 *       ({@code System.err}):</b> проверка «для маршрута нет записи» и {@code null} в истории выполняются
 *       в слушателе списка. JavaFX печатает их исключения и продолжает работу — вызывающий код исключения
 *       не получает.</li>
 *   <li><b>Режим перехода выбирает вызывающий код:</b> обычный {@code addLast} записывает каждый вход как
 *       отдельный шаг; проверка {@code if (!backStack.contains(route)) backStack.addLast(route)} обеспечивает
 *       режим «один экземпляр экрана с этими данными».</li>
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
 * <p>Экраны не знают ни про список истории, ни про {@code NavHost}: они принимают в конструкторе
 * обычные функции обратного вызова ({@code Runnable}, {@code Consumer}), а связь с {@code backStack}
 * настраивается там, где создаётся {@code NavHost}.
 */
package by.gdev.navigationfx.navigation;
