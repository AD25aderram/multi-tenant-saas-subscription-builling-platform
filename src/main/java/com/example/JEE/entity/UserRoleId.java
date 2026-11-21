package com.example.JEE.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable @Getter @Setter @NoArgsConstructor @EqualsAndHashCode
public class UserRoleId implements Serializable {
    @Column(name="user_id") private UUID userId;
    @Column(name="role_id") private UUID roleId;
}
