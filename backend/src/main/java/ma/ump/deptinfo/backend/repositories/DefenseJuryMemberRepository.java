package ma.ump.deptinfo.backend.repositories;

import ma.ump.deptinfo.backend.entities.DefenseJuryMember;
import ma.ump.deptinfo.backend.entities.DefenseJuryMemberId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DefenseJuryMemberRepository extends JpaRepository<DefenseJuryMember, DefenseJuryMemberId> {

    List<DefenseJuryMember> findByDefenseId(Long defenseId);

    void deleteByDefenseId(Long defenseId);
}
