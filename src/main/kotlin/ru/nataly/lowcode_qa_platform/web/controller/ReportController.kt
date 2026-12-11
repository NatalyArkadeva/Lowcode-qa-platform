package ru.nataly.lowcode_qa_platform.web.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.*
import ru.nataly.lowcode_qa_platform.domain.model.ExecutionSummary
import ru.nataly.lowcode_qa_platform.domain.model.TransactionLog
import ru.nataly.lowcode_qa_platform.repository.TransactionLogRepository
import ru.nataly.lowcode_qa_platform.service.TestExecutionService
import java.util.*

@RestController
@RequestMapping("/api/reports/executions")
@Tag(name = "Отчёты и трассировка", description = "Просмотр пошаговых HTTP/SQL-логов и сводной аналитики")
class ReportController(
    private val service: TestExecutionService,
    private val logs: TransactionLogRepository
) {

    @Operation(
        summary = "Пошаговая HTTP/SQL-трассировка сессии",
        description = "Возвращает все записанные шаги сессии или только шаги с превышением порога SLA (> 500 мс)"
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Список транзакций получен"),
        ApiResponse(responseCode = "404", description = "Сессия не найдена")
    )
    @GetMapping("/{id}/logs")
    fun logs(
        @PathVariable id: UUID,
        @RequestParam(defaultValue = "false") slaBreachOnly: Boolean
    ): List<TransactionLog> {
        service.get(id)
        return logs.getLogsByExecutionId(id, slaBreachOnly)
    }

    @Operation(
        summary = "Аналитическая сводка по сессии",
        description = "Возвращает число шагов, количество ошибок, нарушений SLA и среднее время отклика"
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Сводка сформирована"),
        ApiResponse(responseCode = "404", description = "Сессия не найдена")
    )
    @GetMapping("/{id}/summary")
    fun summary(@PathVariable id: UUID): ExecutionSummary {
        service.get(id)
        return logs.summary(id)
    }
}
