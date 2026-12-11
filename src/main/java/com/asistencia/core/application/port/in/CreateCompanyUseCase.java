package com.asistencia.core.application.port.in;

/** Operador: da de alta una empresa nueva. */
public interface CreateCompanyUseCase {

    CreatedCompany create(NewCompany company);

    record NewCompany(String code, String name, String primaryColor) {
    }

    record CreatedCompany(String code, String name) {
    }
}
