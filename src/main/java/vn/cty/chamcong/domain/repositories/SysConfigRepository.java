package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.cty.chamcong.domain.entities.SysConfig;

import java.util.List;

public interface SysConfigRepository extends JpaRepository<SysConfig, String> {

    List<SysConfig> findByGroupName(String groupName);
}
