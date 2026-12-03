package com.asistencia.infraestructura.salida.persistencia;

import jakarta.persistence.*;

/** Fila de la tabla empleado. Solo existe en la infraestructura: el dominio usa Empleado. */
@Entity
@Table(name = "empleado")
public class EmpleadoEntidad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 10)
    public String codigo;

    @Column(nullable = false, length = 120)
    public String nombre;

    @Column(length = 80)
    public String cargo;

    @Column(name = "pin_hash", nullable = false, length = 60)   // un hash bcrypt mide 60
    public String pinHash;

    @Column(nullable = false)
    public boolean activo = true;
}
