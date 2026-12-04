package team.anonyms.athletelink.requestservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableConfigurationProperties(KafkaTopicProperties.class)
@EnableScheduling
public class KafkaConfiguration {
    @Bean
    public NewTopic requestParticipantChangesTopic(KafkaTopicProperties topics) {
        return TopicBuilder.name(topics.requestParticipantChanges()).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic activityRequestsChangesTopic(KafkaTopicProperties topics) {
        return TopicBuilder.name(topics.activityRequestsChanges()).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic gameRepliesTopic(KafkaTopicProperties topics) {
        return TopicBuilder.name(topics.gameReplies()).partitions(3).replicas(1).build();
    }
}
