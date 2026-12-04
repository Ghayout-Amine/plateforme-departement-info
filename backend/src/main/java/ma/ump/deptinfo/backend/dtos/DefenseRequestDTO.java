package ma.ump.deptinfo.backend.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.ump.deptinfo.backend.entities.DefenseMode;
import ma.ump.deptinfo.backend.entities.JuryRole;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Corps de PUT /api/internships/{id}/defense : planification de la soutenance. */
public class DefenseRequestDTO {

    @NotNull(message = "La date de soutenance est obligatoire")
    private LocalDate defenseDate;

    @NotNull(message = "L'heure de début est obligatoire")
    private LocalTime startTime;

    @NotNull(message = "L'heure de fin est obligatoire")
    private LocalTime endTime;

    @NotNull(message = "Le mode (salle ou en ligne) est obligatoire")
    private DefenseMode mode;

    // Obligatoire en mode ONSITE
    private Long salleId;

    // Obligatoire en mode ONLINE
    @Size(max = 255, message = "Le lien ne doit pas dépasser 255 caractères")
    private String meetingLink;

    @NotEmpty(message = "Le jury est obligatoire")
    @Valid
    private List<JuryMemberRequest> jury;

    /** Un membre du jury choisi par le département (l'encadrant est ajouté automatiquement). */
    public static class JuryMemberRequest {
        @NotNull(message = "L'enseignant du jury est obligatoire")
        private Long teacherId;

        @NotNull(message = "Le rôle dans le jury est obligatoire")
        private JuryRole role;

        public Long getTeacherId() { return teacherId; }
        public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
        public JuryRole getRole() { return role; }
        public void setRole(JuryRole role) { this.role = role; }
    }

    public LocalDate getDefenseDate() { return defenseDate; }
    public void setDefenseDate(LocalDate defenseDate) { this.defenseDate = defenseDate; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public DefenseMode getMode() { return mode; }
    public void setMode(DefenseMode mode) { this.mode = mode; }
    public Long getSalleId() { return salleId; }
    public void setSalleId(Long salleId) { this.salleId = salleId; }
    public String getMeetingLink() { return meetingLink; }
    public void setMeetingLink(String meetingLink) { this.meetingLink = meetingLink; }
    public List<JuryMemberRequest> getJury() { return jury; }
    public void setJury(List<JuryMemberRequest> jury) { this.jury = jury; }
}
