package interview.guide.modules.interviewschedule;

import interview.guide.common.result.Result;
import interview.guide.modules.interviewschedule.model.CreateInterviewRequest;
import interview.guide.modules.interviewschedule.model.InterviewScheduleDTO;
import interview.guide.modules.interviewschedule.model.InterviewStatus;
import interview.guide.modules.interviewschedule.model.ParseRequest;
import interview.guide.modules.interviewschedule.model.ParseResponse;
import interview.guide.modules.interviewschedule.service.InterviewParseService;
import interview.guide.modules.interviewschedule.service.InterviewScheduleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Interview schedule manager controller
 * Interview Schedule Management Controller
 */
@Slf4j
@RestController
@RequestMapping("/api/interview-schedule")
@RequiredArgsConstructor
public class InterviewScheduleController {

    private final InterviewScheduleService scheduleService;
    private final InterviewParseService parseService;

    /**
     * Parsing interview solicitations
     *
     * @param request Parsing request
     * @return Parsing Results
     */
    @PostMapping("/parse")
    public Result<ParseResponse> parse(@Valid @RequestBody ParseRequest request) {
        log.info("Request received, source: {}", request.getSource());
        ParseResponse response = parseService.parse(request.getRawText(), request.getSource());
        return Result.success(response);
    }

    /**
     * Create interview record
     *
     * @param request Create Request
     * @return Created interview records
     */
    @PostMapping
    public Result<InterviewScheduleDTO> create(@Valid @RequestBody CreateInterviewRequest request) {
        log.info("Create interview logs: {} - {}", request.getCompanyName(), request.getPosition());
        InterviewScheduleDTO dto = scheduleService.create(request);
        return Result.success(dto);
    }

    /**
     * Access to interview records based on ID
     *
     * @param id Interview log ID
     * @return Details of interview records
     */
    @GetMapping("/{id}")
    public Result<InterviewScheduleDTO> getById(@PathVariable Long id) {
        InterviewScheduleDTO dto = scheduleService.getById(id);
        return Result.success(dto);
    }

    /**
     * Access to interview logs
     *
     * @param status Status Filter (optional)
     * @param start Start time (optional)
     * @param end End of period (optional)
     * @return List of interview records
     */
    @GetMapping
    public Result<List<InterviewScheduleDTO>> getAll(
        @RequestParam(required = false) String status,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end
    ) {
        List<InterviewScheduleDTO> list = scheduleService.getAll(status, start, end);
        return Result.success(list);
    }

    /**
     * Update interview records
     *
     * @param id Interview log ID
     * @param request Update request
     * @return Updated interview records
     */
    @PutMapping("/{id}")
    public Result<InterviewScheduleDTO> update(
        @PathVariable Long id,
        @Valid @RequestBody CreateInterviewRequest request
    ) {
        log.info("Update interview log: ID ={}", id);
        InterviewScheduleDTO dto = scheduleService.update(id, request);
        return Result.success(dto);
    }

    /**
     * Delete interview records
     *
     * @param id Interview log ID
     * @return Successful response
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        log.info("Delete interview log: ID ={}", id);
        scheduleService.delete(id);
        return Result.success(null);
    }

    /**
     * Update interview status
     *
     * @param id Interview log ID
     * @param status New Status
     * @return Updated interview records
     */
    @RequestMapping(path = "/{id}/status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    public Result<InterviewScheduleDTO> updateStatus(
        @PathVariable Long id,
        @RequestParam InterviewStatus status
    ) {
        log.info("Update interview status: ID ={}, status={}", id, status);
        InterviewScheduleDTO dto = scheduleService.updateStatus(id, status);
        return Result.success(dto);
    }
}
