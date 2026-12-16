package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.PermissionDto;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.service.UserService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/permissions")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class PermissionResource {

    @Inject
    private UserService userService;

    @GET
    @RequirePermission(Permissions.PERMISSION_READ)
    public List<PermissionDto> lister() {
        return userService.consulterPermissions();
    }
}
