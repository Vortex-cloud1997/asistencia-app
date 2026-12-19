package com.asistencia.core.application.port.in;

import java.util.List;

/**
 * Cumplir lo que dice el aviso de privacidad de cada empresa: pasados sus días, a cada marca se le borran la foto y
 * la ubicación. La marca se queda (quién, cuándo, tipo, sede, fuera de zona y la dirección de red).
 */
public interface PurgePunchDataUseCase {

    /** Una pasada por todas las empresas con datos por borrar. Si una falla, las demás siguen. */
    List<CompanyPurge> borrarVencidos();

    /**
     * @param days    los del aviso vigente de la empresa al momento de borrar
     * @param punches cuántas marcas perdieron su foto o ubicación en esta pasada
     * @param error   null si salió bien; si no, por qué falló (se reintenta en la próxima pasada)
     */
    record CompanyPurge(Long companyId, int days, int punches, String error) {
    }
}
