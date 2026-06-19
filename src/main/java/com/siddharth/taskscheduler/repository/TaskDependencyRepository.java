package com.siddharth.taskscheduler.repository;

import com.siddharth.taskscheduler.model.TaskDependency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TaskDependencyRepository extends JpaRepository<TaskDependency, Long> {

    List<TaskDependency> findByTaskId(Long taskId);

    List<TaskDependency> findByTaskIdIn(Collection<Long> taskIds);

    List<TaskDependency> findByDependsOnTaskId(Long dependsOnTaskId);

    boolean existsByDependsOnTaskId(Long dependsOnTaskId);

    void deleteByTaskId(Long taskId);
}
