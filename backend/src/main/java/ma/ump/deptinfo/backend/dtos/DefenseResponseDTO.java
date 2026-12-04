package ma.ump.deptinfo.backend.dtos;

import ma.ump.deptinfo.backend.entities.DefenseMode;
import ma.ump.deptinfo.backend.entities.DefenseStatus;
import ma.ump.deptinfo.backend.entities.JuryRole;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class DefenseResponseDTO {
    private Long id;
    private Long internshipId;
    private LocalDate defenseDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private DefenseMode mode;
    private String meetingLink;
    private Long salleId;
    private String salleName;
    private BigDecimal finalScore;
    private String mention;
    private DefenseStatus status;
    private List<JuryMemberResponse> jury;

    public static class JuryMemberResponse {
        private Long teacherId;
        private String teacherName;
        private JuryRole role;

        public JuryMemberResponse() {
        }

        public JuryMemberResponse(Long teacherId, String teacherName, JuryRole role) {
            this.teacherId = teacherId;
            this.teacherName = teacherName;
            this.role = role;
        }

        public Long getTeacherId() { return teacherId; }
        public String getTeacherName() { return teacherName; }
        public JuryRole getRole() { return role; }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getInternshipId() { return internshipId; }
    public void setInternshipId(Long internshipId) { this.internshipId = internshipId; }
    public LocalDate getDefenseDate() { return defenseDate; }
    public void setDefenseDate(LocalDate defenseDate) { this.defenseDate = defenseDate; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public DefenseMode getMode() { return mode; }
    public void setMode(DefenseMode mode) { this.mode = mode; }
    public String getMeetingLink() { return meetingLink; }
    public void setMeetingLink(String meetingLink) { this.meetingLink = meetingLink; }
    public Long getSalleId() { return salleId; }
    public void setSalleId(Long salleId) { this.salleId = salleId; }
    public String getSalleName() { return salleName; }
    public void setSalleName(String salleName) { this.salleName = salleName; }
    public BigDecimal getFinalScore() { return finalScore; }
    public void setFinalScore(BigDecimal finalScore) { this.finalScore = finalScore; }
    public String getMention() { return mention; }
    public void setMention(String mention) { this.mention = mention; }
    public DefenseStatus getStatus() { return status; }
    public void setStatus(DefenseStatus status) { this.status = status; }
    public List<JuryMemberResponse> getJury() { return jury; }
    public void setJury(List<JuryMemberResponse> jury) { this.jury = jury; }
}
