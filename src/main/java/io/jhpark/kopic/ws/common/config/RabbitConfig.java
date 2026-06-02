package io.jhpark.kopic.ws.common.config;


import io.jhpark.kopic.ws.common.lifecycle.LifecyclePhases;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
@EnableConfigurationProperties({ RabbitProperties.class, NodeProperties.class })
public class RabbitConfig {

	@Bean
	public TopicExchange engineOutboundExchange(RabbitProperties rabbitProperties) {
		return new TopicExchange(rabbitProperties.outboundExchange(), true, false);
	}

	@Bean
	public Queue rabbitNodeQueue(
		RabbitProperties rabbitProperties,
		NodeProperties nodeProperties
	) {
		return QueueBuilder
			.nonDurable(rabbitProperties.queueName(nodeProperties.nodeId()))
			.autoDelete()
			.build();
	}

	@Bean
	public Binding engineEventBinding(
		Queue rabbitNodeQueue,
		RabbitProperties rabbitProperties,
		NodeProperties nodeProperties,
		TopicExchange engineOutboundExchange
	) {
		return BindingBuilder.bind(rabbitNodeQueue)
			.to(engineOutboundExchange)
			.with(rabbitProperties.inboundRoutingKey(nodeProperties.nodeId()));
	}

	// @Bean
	// public MessageConverter rabbitJsonMessageConverter() {
	// 	return new JacksonJsonMessageConverter();
	// }

	@Bean
	public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
		RabbitTemplate rabbitTemplate = new RabbitTemplate(connectionFactory);
		// rabbitTemplate.setMessageConverter(rabbitJsonMessageConverter);
		return rabbitTemplate;
	}

	@Bean
	public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connectionFactory) {
		SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
		factory.setConnectionFactory(connectionFactory);
		factory.setPhase(LifecyclePhases.RABBIT_LISTENER);
		// factory.setMessageConverter(rabbitJsonMessageConverter);
		return factory;
	}
}
