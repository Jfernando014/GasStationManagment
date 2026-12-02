package com.edu.unicauca.gasstation.backend.sales.exception;
public class SalesTargetRevisionConflictException extends RuntimeException {
 public SalesTargetRevisionConflictException() { super("La meta cambió o ya existe. Consulta su revisión vigente antes de guardar."); }
}
