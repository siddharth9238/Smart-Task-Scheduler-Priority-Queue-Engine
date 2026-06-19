package com.siddharth.taskscheduler.repository;

import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByStatusIn(Collection<TaskStatus> statuses);
}
