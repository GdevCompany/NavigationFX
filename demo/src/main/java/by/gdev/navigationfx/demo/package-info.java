/**
 * Запускаемый пример библиотеки NavigationFX: окно с двумя вкладками, на каждой — свой уровень
 * навигации со своей историей переходов.
 *
 * <h2>Что показывает пример</h2>
 * <ul>
 *   <li><b>Историей управляет приложение.</b> {@link by.gdev.navigationfx.demo.Section} создаёт
 *       {@code ObservableList<SectionRoute>} и сам вызывает {@code addLast} и {@code removeLast}.
 *       {@link by.gdev.navigationfx.navigation.NavHost} только следит за этим списком.</li>
 *   <li><b>Маршруты уровня собраны в один {@code sealed interface}.</b> Это
 *       {@link by.gdev.navigationfx.demo.SectionRoute}: конструктор {@code NavHost} перебирает его
 *       реализации и требует {@link by.gdev.navigationfx.navigation.NavEntry} для каждой из них.</li>
 *   <li><b>Параметры перехода живут в {@code record}.</b> Экран получает {@code text} и {@code depth}
 *       через конструктор своей фабрики и ничего не знает про навигацию.</li>
 *   <li><b>Состояние экрана сохраняется само.</b> Введённый в поле ввода текст остаётся на месте после
 *       возврата назад, пока его маршрут лежит в истории.</li>
 *   <li><b>Разные экземпляры маршрута — разные экраны.</b> «Открыть следующий Details» добавляет новый
 *       объект с теми же данными, и его поле ввода живёт отдельно от предыдущего шага.</li>
 *   <li><b>Кэш отключается вторым аргументом {@code NavEntry}.</b> Экран {@code Uncached} зарегистрирован
 *       как {@code new NavEntry<SectionRoute.Uncached>(false, route -> …) { }} и показывает номер сборки,
 *       который увеличивается при каждом показе.</li>
 *   <li><b>Истории разделены.</b> У каждой вкладки свой список и свой {@code NavHost}, поэтому переходы
 *       в одном разделе не трогают другой.</li>
 *   <li><b>Дополнительный слой размещается вне {@code NavHost}.</b> Строка состояния добавлена в
 *       {@code BorderPane} рядом с {@code NavHost}, а не в {@code getChildren()} последнего.</li>
 * </ul>
 *
 * <h2>Классы</h2>
 * <ul>
 *   <li>{@link by.gdev.navigationfx.demo.DemoApp} — класс {@code Application}: окно и вкладки.</li>
 *   <li>{@link by.gdev.navigationfx.demo.Section} — один уровень навигации: список истории,
 *       {@code NavHost} и фабрики экранов.</li>
 *   <li>{@link by.gdev.navigationfx.demo.SectionRoute} — маршруты этого уровня.</li>
 * </ul>
 *
 * <p>Запуск: {@code gradlew :demo:run}. Пример не публикуется и не подключается как зависимость.
 */
package by.gdev.navigationfx.demo;
