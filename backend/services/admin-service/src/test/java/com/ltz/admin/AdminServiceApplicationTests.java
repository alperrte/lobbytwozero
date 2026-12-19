package com.ltz.admin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.ScheduledTask;

@SpringBootTest
class AdminServiceApplicationTests {
	@Autowired
	private ScheduledAnnotationBeanPostProcessor scheduling;

	@Test
	void schedulesModerationDelivery() {
		assertThat(scheduling.getScheduledTasks()).extracting(ScheduledTask::toString)
				.anyMatch(task -> task.endsWith("CommunityModerationDelivery.deliverNext"));
	}

}
