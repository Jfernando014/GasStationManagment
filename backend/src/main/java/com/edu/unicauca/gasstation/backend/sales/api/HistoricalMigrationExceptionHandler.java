package com.edu.unicauca.gasstation.backend.sales.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Errors of the historical migration screen that are not part of the row report.
 *
 * @author javiersolanop777
 */
@RestControllerAdvice(assignableTypes = HistoricalMigrationController.class)
public class HistoricalMigrationExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleInvalidFile(IllegalArgumentException prmException) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_MIGRATION_FILE", prmException.getMessage());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ProblemDetail handleMissingFile(MissingServletRequestPartException prmException) {
        return problem(HttpStatus.BAD_REQUEST, "MISSING_MIGRATION_FILE", "Debe adjuntar un archivo CSV o XLSX");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException prmException) {
        return problem(HttpStatus.PAYLOAD_TOO_LARGE, "MIGRATION_FILE_TOO_LARGE",
                "El archivo supera el límite permitido");
    }

    private static ProblemDetail problem(HttpStatus prmStatus, String prmCode, String prmDetail) {
        ProblemDetail objProblem = ProblemDetail.forStatusAndDetail(prmStatus, prmDetail);
        objProblem.setProperty("code", prmCode);
        return objProblem;
    }
}
