package com.example.JEE.entity;

import jakarta.persistence.*;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="roles") @Getter @Setter
public class Role {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(nullable=false,unique=true,length=50) private String name;

    @OneToMany(mappedBy="role",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<UserRole> userRoles = new LinkedHashSet<>();

    @Transient
    public Set<AppUser> getUsers() {
        return userRoles.stream().map(UserRole::getUser).collect(Collectors.toUnmodifiableSet());
    }
}
