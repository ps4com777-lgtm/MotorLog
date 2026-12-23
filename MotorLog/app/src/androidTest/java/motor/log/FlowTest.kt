package motor.log

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

/** Run on a clean emulator. Never signs out a pre-existing user. */
class FlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun await(text: String) {
        ui.waitUntil(20000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        await(text)
        ui.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun type(index: Int, value: String) {
        ui.onAllNodes(hasSetTextAction())[index].performScrollTo().performTextReplacement(value)
    }

    private fun snapshot(name: String) {
        ui.waitForIdle()
        val device = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        android.os.SystemClock.sleep(650)
        val frame = device.uiAutomation.takeScreenshot()
        device.targetContext.openFileOutput("$name.png", 0).use {
            frame.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun registerAndAddVehicle() {
        await("Войти")
        snapshot("login")
        tap("Создать аккаунт")
        type(0, "Анна")
        type(1, "test" + System.currentTimeMillis())
        type(2, "sample123")
        type(3, "sample123")
        tap("Зарегистрироваться")
        await("Первый автомобиль")
        ui.onNodeWithText("Добавить автомобиль").performClick()
        await("Марка *")
        type(0, "Ford")
        type(1, "Mondeo")
        type(2, "рестайлинг 2")
        tap("Mk III · рестайлинг 2 · 2005–2007")
        fun choose(label:String, option:String) {
            ui.onNodeWithContentDescription("Варианты · $label").performScrollTo().performClick()
            tap(option)
        }
        choose("Год выпуска *","2005")
        type(4, "238000")
        ui.runOnIdle { ui.activity.currentFocus?.clearFocus() }
        android.os.SystemClock.sleep(450)
        choose("Кузов","Седан")
        type(6,"130")
        tap("2.0L TDCi (130 л.с.)")
        choose("Топливо","Дизель")
        choose("Коробка передач","МКПП · 6 ст.")
        choose("Привод","Передний")
        snapshot("variants")
        type(6,"145")
        ui.onNodeWithText("МКПП · 6 ст.").assertDoesNotExist()
        type(6,"130")
        tap("2.0L TDCi (130 л.с.)")
        choose("Топливо","Дизель")
        choose("Коробка передач","МКПП · 6 ст.")
        choose("Привод","Передний")
        tap("Выбрать снимок")
        await("Удалить фото")
        tap("Сохранить")
        await("Ford Mondeo")
        tap("Подробнее")
        ui.onNodeWithText("МКПП · 6 ст.",substring=true).assertExists()
        tap("Свернуть")
        tap("+ Добавить работу")
        snapshot("add-work")
        tap("Записать ТО")
        tap("Моторное масло")
        await("Название работы")
        type(2, "230000")
        type(6, "3100")
        type(7, "900")
        type(8, "10000")
        tap("Сохранить")
        await("Осталось · 2\u00a0000 км (до 240\u00a0000)")
        ui.onNodeWithContentDescription("Назад").performScrollTo()
        snapshot("car")
        tap("+ Добавить работу")
        tap("Записать ремонт")
        await("Название работы")
        ui.onNodeWithText("Название работы").performTextReplacement("Мой ремонт")
        tap("Выбрать деталь")
        await("Поиск по названию")
        ui.onNodeWithText("Поиск по названию").performTextReplacement("генерат")
        tap("Генератор")
        ui.onNodeWithText("Мой ремонт").assertExists()
        tap("Сохранить")
        await("Мой ремонт")
        tap("+ Добавить работу")
        tap("Запланировать работу")
        await("Название работы")
        ui.onNodeWithText("Название работы").performTextReplacement("Заменить фильтр")
        tap("Сохранить")
        await("Заменить фильтр")
        tap("Редактировать")
        tap("Удалить")
        ui.onNodeWithText("Подтвердить").performClick()
        await("Нет активных задач")
        ui.onNodeWithContentDescription("Назад").performScrollTo()
        ui.onNodeWithContentDescription("Назад").performClick()
        await("Гараж")
        snapshot("garage")
        ui.activityRule.scenario.recreate()
        await("Ford Mondeo")
        ui.onNodeWithText("История").performClick()
        await("Моторное масло")
        snapshot("history")
        ui.onNodeWithText("Задачи").performClick()
        tap("+ Задача")
        await("Название работы")
        ui.onNodeWithText("Название работы").performTextReplacement("Ремонт генератора")
        tap("Сохранить")
        tap("Начать работу")
        ui.waitUntil(10000) { ui.onAllNodesWithText("В процессе", substring=true).fetchSemanticsNodes().isNotEmpty() }
        snapshot("tasks")
        tap("Завершить")
        await("Результат работы")
        ui.onNodeWithText("Работа, ₽").performScrollTo().performTextReplacement("500")
        tap("Подтвердить выполнение")
        await("Нет активных задач")
        ui.onNodeWithText("История").performClick()
        await("Ремонт генератора")
        ui.onAllNodesWithText("Ремонт генератора").assertCountEquals(1)
        ui.onNodeWithText("Профиль").performClick()
        tap("Выйти из аккаунта")
        await("Войти")
    }
}
