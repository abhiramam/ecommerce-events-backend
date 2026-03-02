package com.liftlab.ecommerceevents.controller;

import com.liftlab.ecommerceevents.model.EventRequest;
import com.liftlab.ecommerceevents.service.EventService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void ingest(@RequestBody EventRequest request) {
        eventService.ingest(request);
    }
}
