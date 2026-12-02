package ma.ump.deptinfo.backend.entities;

import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * PGDI2026-102 (US67) : offre de stage enregistrée par un étudiant et suivi de sa candidature.
 * Table application_trackings du MLD v02. Les offres externes ne sont pas stockées en base
 * (elles viennent de Jooble/JSearch à la demande) : leurs informations utiles sont donc copiées ici,
 * ce qui garde le suivi lisible même quand l'annonce disparaît du site d'origine.
 */
@Entity
@Table(name = "application_trackings",
        uniqueConstraints = @UniqueConstraint(name = "uq_tracking_student_url", columnNames = {"student_id", "offer_url"}),
        indexes = @Index(name = "idx_tracking_student_status", columnList = "student_id, status"))
public class ApplicationTracking extends BaseEntity {

    @Column(name = "position_title", nullable = false, length = 255)
    private String positionTitle;

    @Column(name = "company_name", nullable = false, length = 200)
    private String companyName;

    @Column(length = 150)
    private String location;

    // Lien de l'annonce ; NULL pour une candidature trouvée ailleurs et saisie à la main
    @Column(name = "offer_url", length = 700)
    private String offerUrl;

    // Fournisseur de l'offre (Jooble, JSearch, Manuel…) et identifiant chez lui
    @Column(length = 30)
    private String source;

    @Column(name = "external_id", length = 150)
    private String externalId;

    @Column(length = 1000)
    private String snippet;

    @Column(name = "posted_date")
    private LocalDate postedDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status = ApplicationStatus.TO_REVIEW;

    @Column(name = "applied_at")
    private LocalDate appliedAt;

    @Column(name = "next_step_at")
    private LocalDate nextStepAt;

    @Column(length = 2000)
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    public ApplicationTracking() {
    }

    public String getPositionTitle() { return positionTitle; }
    public void setPositionTitle(String positionTitle) { this.positionTitle = positionTitle; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getOfferUrl() { return offerUrl; }
    public void setOfferUrl(String offerUrl) { this.offerUrl = offerUrl; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getSnippet() { return snippet; }
    public void setSnippet(String snippet) { this.snippet = snippet; }
    public LocalDate getPostedDate() { return postedDate; }
    public void setPostedDate(LocalDate postedDate) { this.postedDate = postedDate; }
    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public LocalDate getAppliedAt() { return appliedAt; }
    public void setAppliedAt(LocalDate appliedAt) { this.appliedAt = appliedAt; }
    public LocalDate getNextStepAt() { return nextStepAt; }
    public void setNextStepAt(LocalDate nextStepAt) { this.nextStepAt = nextStepAt; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
}
