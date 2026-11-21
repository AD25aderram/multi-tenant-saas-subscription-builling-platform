package com.example.JEE.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="user_roles") @Getter @Setter
public class UserRole {
    @EmbeddedId private UserRoleId id;
    @MapsId("userId") @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id") private AppUser user;
    @MapsId("roleId") @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="role_id") private Role role;
}
