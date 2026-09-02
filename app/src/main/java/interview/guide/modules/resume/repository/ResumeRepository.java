package interview.guide.modules.resume.repository;

import interview.guide.modules.resume.model.ResumeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;


@Repository
public interface ResumeRepository extends JpaRepository<ResumeEntity, Long> {


    Optional<ResumeEntity> findByFileHash(String fileHash);


    boolean existsByFileHash(String fileHash);
}
