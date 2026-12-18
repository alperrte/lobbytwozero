package com.ltz.recommendation.api.controller;

import com.ltz.recommendation.application.service.EventRecommendationService;
import com.ltz.recommendation.application.service.EventRecommendationService.Result;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REC-15. İzleyici kimliği yalnız token'dan gelir; istemci etkinlik veya kullanıcı kimliği veremez. */
@RestController
@RequestMapping("/api/v1/recommendation")
public class EventRecommendationController {
    private final EventRecommendationService service;
    public EventRecommendationController(EventRecommendationService service) { this.service = service; }

    @GetMapping("/events")
    public ResponseEntity<Result> events(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Integer size) {
        return ControllerSupport.noStore(service.recommend(ControllerSupport.actor(jwt), size));
    }
}
