package ru.mesh.dtop.widget

import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Приёмник виджета «Расписание». */
class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ScheduleWidget()
}
