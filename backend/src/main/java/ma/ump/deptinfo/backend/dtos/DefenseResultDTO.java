package ma.ump.deptinfo.backend.dtos;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Corps de PUT /api/internships/{id}/defense/result : note finale /20. */
public class DefenseResultDTO {

    @NotNull(message = "La note finale est obligatoire")
    @DecimalMin(value = "0", message = "La note doit être comprise entre 0 et 20")
    @DecimalMax(value = "20", message = "La note doit être comprise entre 0 et 20")
    private BigDecimal finalScore;

    public BigDecimal getFinalScore() { return finalScore; }
    public void setFinalScore(BigDecimal finalScore) { this.finalScore = finalScore; }
}
