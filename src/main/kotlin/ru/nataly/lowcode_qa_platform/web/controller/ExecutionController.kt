package ru.nataly.lowcode_qa_platform.web.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.camunda.bpm.engine.RepositoryService
import org.camunda.bpm.engine.RuntimeService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import ru.nataly.lowcode_qa_platform.domain.exception.ProcessNotDeployedException
import ru.nataly.lowcode_qa_platform.domain.model.ExecutionStatus
import ru.nataly.lowcode_qa_platform.service.TestExecutionService
import ru.nataly.lowcode_qa_platform.web.dto.ExecutionView
import ru.nataly.lowcode_qa_platform.web.dto.StartRequest
import ru.nataly.lowcode_qa_platform.web.dto.StatusRequest
import ru.nataly.lowcode_qa_platform.web.dto.toView
import java.util.*

@RestController
@RequestMapping("/api/executions")
@Tag(name = "Тестовые сессии", description = "Запуск, фильтрация и управление статусами автотестов")
class ExecutionController(
    private val runtimeService: RuntimeService,
    private val repositoryService: RepositoryService,
    private val service: TestExecutionService
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val allowedSources = setOf("Manual", "GitLab_CI", "Scheduler")

    @Operation(
        summary = "Запуск тестовой сессии",
        description = "Создаёт сессию запуска по UUID тестового набора и запускает BPMN-процесс в Camunda"
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Тест успешно завершён (SUCCESS)"),
        ApiResponse(responseCode = "202", description = "Тест запущен асинхронно"),
        ApiResponse(responseCode = "400", description = "Ошибка валидации входных параметров"),
        ApiResponse(responseCode = "404", description = "Тестовый сценарий не найден"),
        ApiResponse(responseCode = "409", description = "BPMN-схема не развёрнута в движке"),
        ApiResponse(responseCode = "422", description = "Тест завершён с ошибкой шага (FAILED)")
    )
    @PostMapping("/{suiteId}/start")
    fun start(
        @PathVariable suiteId: UUID,
        @RequestBody(required = false) body: StartRequest?,
        auth: Authentication
    ): ResponseEntity<ExecutionView> {
        val request = body ?: StartRequest()
        if (request.triggerSource !in allowedSources) {
            throw IllegalArgumentException("Неизвестный источник: ${request.triggerSource}")
        }
        if (request.variables.keys.any { it.isBlank() }) {
            throw IllegalArgumentException("Имена переменных не должны быть пустыми")
        }
        val processKey = service.findProcessKey(suiteId)
            ?: throw NoSuchElementException("Сценарий $suiteId не найден")
        val deployed = repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(processKey).count()
        if (deployed == 0L) throw ProcessNotDeployedException(processKey)

        val id = service.createExecution(suiteId, auth.name, request.triggerSource)
        service.changeStatus(id, ExecutionStatus.RUNNING)
        try {
            runtimeService.startProcessInstanceByKey(
                processKey, id.toString(), request.variables
            )
        } catch (ex: Exception) {
            log.warn("Сессия {} завершилась ошибкой: {}", id, ex.message)
            service.failIfRunning(id)
        }
        val view = service.get(id).toView()
        val code = when (view.status) {
            ExecutionStatus.SUCCESS -> HttpStatus.OK
            ExecutionStatus.FAILED -> HttpStatus.UNPROCESSABLE_ENTITY
            else -> HttpStatus.ACCEPTED
        }
        return ResponseEntity.status(code).body(view)
    }

    @Operation(summary = "Список тестовых сессий", description = "Возвращает список сессий с фильтрацией по статусу и сценарию")
    @GetMapping
    fun list(
        @RequestParam(required = false) status: ExecutionStatus?,
        @RequestParam(required = false) suiteId: UUID?,
        @RequestParam(defaultValue = "100") limit: Int
    ): List<ExecutionView> = service.list(status, suiteId, limit).map { it.toView() }

    @Operation(summary = "Получение сессии по UUID")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Данные сессии найдены"),
        ApiResponse(responseCode = "404", description = "Сессия не найдена")
    )
    @GetMapping("/{id}")
    fun get(@PathVariable id: UUID): ExecutionView = service.get(id).toView()

    @Operation(summary = "Ручная смена статуса сессии", description = "Выполняет переход по правилам конечного автомата ExecutionStatus")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Статус обновлён"),
        ApiResponse(responseCode = "404", description = "Сессия не найдена"),
        ApiResponse(responseCode = "409", description = "Недопустимый переход статуса")
    )
    @PatchMapping("/{id}/status")
    fun changeStatus(@PathVariable id: UUID, @RequestBody body: StatusRequest): ExecutionView {
        val next = body.status ?: throw IllegalArgumentException("Не указан новый статус")
        service.changeStatus(id, next)
        return service.get(id).toView()
    }
}

