package by.gdev.navigationfx;

import java.util.LinkedHashSet;

/**
 * История одного уровня навигации: упорядоченное множество различных маршрутов,
 * где последний элемент — показанный сейчас экран.
 *
 * <p>Это {@link LinkedHashSet}, а не список, и из этого следуют оба правила:
 * повторный вход на маршрут с равными данными историю не удлиняет (дедупликация по
 * {@code equals} маршрута), а {@link #addLast(NavRoute)} переносит уже присутствовавший
 * маршрут в конец — поэтому {@link #getLast()} всегда равен тому, что показано.
 *
 * <p>Равенство маршрутов хост не проверяет и проверить не может: режим выбирает
 * класс маршрута ({@code record} — «тот же экран», класс без {@code equals} —
 * «новое посещение»).
 */
class NavBackStack {

    /** Маршруты уровня в порядке их последних посещений. */
    private final LinkedHashSet<NavRoute> routes = new LinkedHashSet<>();

    /**
     * Ставит маршрут в конец истории: новый — добавляется, уже присутствовавший с
     * равными данными — переносится, не удваивая запись.
     */
    void addLast(NavRoute navRoute) {
        routes.addLast(navRoute);
    }

    /**
     * Снимает последний маршрут.
     *
     * @return снятый маршрут
     */
    NavRoute removeLast() {
        return routes.removeLast();
    }

    /** Последний маршрут — тот, что показан сейчас. */
    NavRoute getLast() {
        return routes.getLast();
    }

    /** Число различных маршрутов в истории. */
    int size() {
        return routes.size();
    }
}
