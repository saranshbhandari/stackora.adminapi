package com.stackora.admin.role;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping
    public List<RoleResponse> list() {
        return roleService.findAll().stream().map(RoleResponse::from).toList();
    }

    @GetMapping("/{roleId}")
    public RoleResponse get(@PathVariable String roleId) {
        return RoleResponse.from(roleService.get(roleId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoleResponse create(@Valid @RequestBody RoleRequest request) {
        return RoleResponse.from(roleService.create(request));
    }

    @PutMapping("/{roleId}")
    public RoleResponse update(@PathVariable String roleId, @Valid @RequestBody RoleRequest request) {
        return RoleResponse.from(roleService.update(roleId, request));
    }

    @DeleteMapping("/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String roleId) {
        roleService.delete(roleId);
    }
}
