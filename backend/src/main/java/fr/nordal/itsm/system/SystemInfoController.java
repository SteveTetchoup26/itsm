package fr.nordal.itsm.system;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Public: smoke tests call it without a user (no security requirement in the contract).
@SecurityRequirements
@RestController
@RequestMapping("/api/v1/system")
class SystemInfoController {

    private final SystemInfoService service;

    SystemInfoController(SystemInfoService service) {
        this.service = service;
    }

    @GetMapping("/info")
    SystemInfo info() {
        return service.info();
    }
}
