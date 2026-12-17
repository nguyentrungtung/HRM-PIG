package vn.hrmpig.shared.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

class RedisPubSubTest {

  @Test
  void publishesAndSubscribesUtf8MessagesAndSwallowsListenerErrors() throws Exception {
    StringRedisTemplate template = mock(StringRedisTemplate.class);
    RedisMessageListenerContainer container = mock(RedisMessageListenerContainer.class);
    SpringRedisPubSub pubSub = new SpringRedisPubSub(template, container);

    String channel = RedisKeys.PUBSUB_PREFIX + "notifications";
    pubSub.publish(channel, "{\"reason\":\"CREATED\"}");
    verify(template).convertAndSend(channel, "{\"reason\":\"CREATED\"}");

    List<String> received = new ArrayList<>();
    final AutoCloseable subscription = pubSub.subscribe(channel, received::add);

    ArgumentCaptor<MessageListener> captor = ArgumentCaptor.forClass(MessageListener.class);
    verify(container).addMessageListener(captor.capture(), eq(ChannelTopic.of(channel)));

    MessageListener listener = captor.getValue();
    byte[] chBytes = channel.getBytes(StandardCharsets.UTF_8);
    listener.onMessage(
        new DefaultMessage(chBytes, "{\"k\":\"v\"}".getBytes(StandardCharsets.UTF_8)), null);
    assertThat(received).containsExactly("{\"k\":\"v\"}");

    subscription.close();
    verify(container).removeMessageListener(listener);

    // Listener exception must not propagate to RedisMessageListenerContainer
    AutoCloseable failing =
        pubSub.subscribe(
            channel,
            msg -> {
              throw new IllegalStateException("boom");
            });
    ArgumentCaptor<MessageListener> failingCaptor = ArgumentCaptor.forClass(MessageListener.class);
    verify(container, org.mockito.Mockito.times(2))
        .addMessageListener(failingCaptor.capture(), any(ChannelTopic.class));
    failingCaptor
        .getAllValues()
        .getLast()
        .onMessage(new DefaultMessage(chBytes, "bad".getBytes(StandardCharsets.UTF_8)), null);
    failing.close();
  }
}
