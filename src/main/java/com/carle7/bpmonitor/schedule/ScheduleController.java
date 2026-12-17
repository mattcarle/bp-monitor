package com.carle7.bpmonitor.schedule;

import jakarta.validation.Valid;
import com.carle7.bpmonitor.results.ResultsMailService;
import com.carle7.bpmonitor.schedule.ScheduleDtos.EmailResultsRequest;
import com.carle7.bpmonitor.schedule.ScheduleDtos.GridDto;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ReadingRequest;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ReminderOffRequest;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ReminderOffResponse;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ScheduleDto;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ScheduleRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ScheduleController {

    private final ScheduleService service;
    private final ResultsMailService results;

    public ScheduleController(ScheduleService service, ResultsMailService results) {
        this.service = service;
        this.results = results;
    }

    @GetMapping("/schedules")
    public List<ScheduleDto> list(Authentication auth) {
        return service.list(auth.getName());
    }

    @PostMapping("/schedules")
    public ResponseEntity<ScheduleDto> create(Authentication auth, @Valid @RequestBody ScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(auth.getName(), request));
    }

    @PutMapping("/schedules/{id}")
    public ScheduleDto update(Authentication auth, @PathVariable Long id, @Valid @RequestBody ScheduleRequest request) {
        return service.update(auth.getName(), id, request);
    }

    @DeleteMapping("/schedules/{id}")
    public ResponseEntity<Void> delete(Authentication auth, @PathVariable Long id) {
        service.delete(auth.getName(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/schedules/{id}/grid")
    public GridDto grid(Authentication auth, @PathVariable Long id) {
        return service.grid(auth.getName(), id);
    }

    @PutMapping("/schedules/{id}/readings")
    public ResponseEntity<Void> saveReading(Authentication auth, @PathVariable Long id,
                                            @Valid @RequestBody ReadingRequest request) {
        service.saveReading(auth.getName(), id, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/schedules/{id}/readings")
    public ResponseEntity<Void> deleteReading(Authentication auth, @PathVariable Long id,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                              @RequestParam int slot) {
        service.deleteReading(auth.getName(), id, date, slot);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/schedules/{id}/email-results")
    public ResponseEntity<ScheduleDto> emailResults(Authentication auth, @PathVariable Long id,
                                                    @Valid @RequestBody EmailResultsRequest request) {
        results.emailResults(auth.getName(), id, request.recipients());
        return ResponseEntity.ok(service.list(auth.getName()).stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow());
    }

    /** Public: the link in reminder emails. The token is the secret. */
    @PostMapping("/reminders/off")
    public ReminderOffResponse remindersOff(@Valid @RequestBody ReminderOffRequest request) {
        return new ReminderOffResponse(service.turnRemindersOff(request.token()));
    }
}
