package com.ultikits.plugins.social.entity;

import org.junit.jupiter.api.*;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@DisplayName("FriendRequest Entity Tests")
class FriendRequestTest {
    private static final long NOW = 1_700_000_000_000L;

    @Nested
    @DisplayName("Constructor")
    class Constructor {

        @Test
        @DisplayName("Should create request with all fields")
        void createWithAllFields() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();
            long timestamp = NOW;

            FriendRequest request = new FriendRequest(sender, "Sender", receiver, timestamp);

            assertThat(request.getSender()).isEqualTo(sender);
            assertThat(request.getSenderName()).isEqualTo("Sender");
            assertThat(request.getReceiver()).isEqualTo(receiver);
            assertThat(request.getTimestamp()).isEqualTo(timestamp);
        }
    }

    @Nested
    @DisplayName("Factory Method")
    class FactoryMethod {

        @Test
        @DisplayName("Should create request with factory method")
        void createRequest() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();
            FriendRequest request = FriendRequest.create(sender, "TestSender", receiver, NOW);

            assertThat(request.getSender()).isEqualTo(sender);
            assertThat(request.getSenderName()).isEqualTo("TestSender");
            assertThat(request.getReceiver()).isEqualTo(receiver);
            assertThat(request.getTimestamp()).isEqualTo(NOW);
        }
    }

    @Nested
    @DisplayName("Expiration Check")
    class ExpirationCheck {

        @Test
        @DisplayName("Should not be expired for recent request")
        void notExpiredRecent() {
            FriendRequest request = FriendRequest.create(
                    UUID.randomUUID(),
                    "Sender",
                    UUID.randomUUID(),
                    NOW
            );

            boolean expired = request.isExpired(60, NOW);

            assertThat(expired).isFalse();
        }

        @Test
        @DisplayName("Should be expired for old request")
        void expiredOld() {
            long oldTimestamp = NOW - 120_000;
            FriendRequest request = new FriendRequest(
                    UUID.randomUUID(),
                    "Sender",
                    UUID.randomUUID(),
                    oldTimestamp
            );

            boolean expired = request.isExpired(60, NOW);

            assertThat(expired).isTrue();
        }

        @Test
        @DisplayName("Should expire only after the timeout")
        void expiresAfterTimeout() {
            long exactTimestamp = NOW - 60_000;
            FriendRequest request = new FriendRequest(
                    UUID.randomUUID(),
                    "Sender",
                    UUID.randomUUID(),
                    exactTimestamp
            );

            assertThat(request.isExpired(60, NOW)).isFalse();
            assertThat(request.isExpired(60, NOW + 1)).isTrue();
        }

        @Test
        @DisplayName("Should not be expired just before timeout")
        void notExpiredJustBefore() {
            long recentTimestamp = NOW - 59_999;
            FriendRequest request = new FriendRequest(
                    UUID.randomUUID(),
                    "Sender",
                    UUID.randomUUID(),
                    recentTimestamp
            );

            boolean expired = request.isExpired(60, NOW);

            assertThat(expired).isFalse();
        }
    }

    @Nested
    @DisplayName("Setters and Getters")
    class SettersAndGetters {

        @Test
        @DisplayName("Should update sender")
        void updateSender() {
            FriendRequest request = FriendRequest.create(
                    UUID.randomUUID(),
                    "OldSender",
                    UUID.randomUUID()
            );

            UUID newSender = UUID.randomUUID();
            request.setSender(newSender);

            assertThat(request.getSender()).isEqualTo(newSender);
        }

        @Test
        @DisplayName("Should update sender name")
        void updateSenderName() {
            FriendRequest request = FriendRequest.create(
                    UUID.randomUUID(),
                    "OldName",
                    UUID.randomUUID()
            );

            request.setSenderName("NewName");

            assertThat(request.getSenderName()).isEqualTo("NewName");
        }

        @Test
        @DisplayName("Should update receiver")
        void updateReceiver() {
            FriendRequest request = FriendRequest.create(
                    UUID.randomUUID(),
                    "Sender",
                    UUID.randomUUID()
            );

            UUID newReceiver = UUID.randomUUID();
            request.setReceiver(newReceiver);

            assertThat(request.getReceiver()).isEqualTo(newReceiver);
        }

        @Test
        @DisplayName("Should update timestamp")
        void updateTimestamp() {
            FriendRequest request = FriendRequest.create(
                    UUID.randomUUID(),
                    "Sender",
                    UUID.randomUUID()
            );

            long newTimestamp = 12345L;
            request.setTimestamp(newTimestamp);

            assertThat(request.getTimestamp()).isEqualTo(newTimestamp);
        }
    }

    @Nested
    @DisplayName("Equality")
    class Equality {

        @Test
        @DisplayName("Should be equal with same data")
        void equalWithSameData() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();

            FriendRequest request1 = new FriendRequest(sender, "Sender", receiver, 1000L);
            FriendRequest request2 = new FriendRequest(sender, "Sender", receiver, 1000L);

            assertThat(request1).isEqualTo(request2);
        }

        @Test
        @DisplayName("Should not be equal with different sender")
        void notEqualDifferentSender() {
            UUID receiver = UUID.randomUUID();

            FriendRequest request1 = new FriendRequest(UUID.randomUUID(), "Sender", receiver, 1000L);
            FriendRequest request2 = new FriendRequest(UUID.randomUUID(), "Sender", receiver, 1000L);

            assertThat(request1).isNotEqualTo(request2);
        }

        @Test
        @DisplayName("Should not be equal to null")
        void notEqualToNull() {
            FriendRequest request = FriendRequest.create(UUID.randomUUID(), "S", UUID.randomUUID());

            assertThat(request).isNotEqualTo(null);
        }

        @Test
        @DisplayName("Should not be equal to different type")
        void notEqualToDifferentType() {
            FriendRequest request = FriendRequest.create(UUID.randomUUID(), "S", UUID.randomUUID());

            assertThat(request).isNotEqualTo("string");
        }

        @Test
        @DisplayName("Should be equal to itself")
        void equalToSelf() {
            FriendRequest request = FriendRequest.create(UUID.randomUUID(), "S", UUID.randomUUID());

            assertThat(request).isEqualTo(request);
        }

        @Test
        @DisplayName("Should have consistent hashCode")
        void consistentHashCode() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();

            FriendRequest r1 = new FriendRequest(sender, "Sender", receiver, 1000L);
            FriendRequest r2 = new FriendRequest(sender, "Sender", receiver, 1000L);

            assertThat(r1.hashCode()).isEqualTo(r2.hashCode());
        }

        @Test
        @DisplayName("Should have different hashCode for different objects")
        void differentHashCode() {
            FriendRequest r1 = new FriendRequest(UUID.randomUUID(), "A", UUID.randomUUID(), 1000L);
            FriendRequest r2 = new FriendRequest(UUID.randomUUID(), "B", UUID.randomUUID(), 2000L);

            assertThat(r1.hashCode()).isNotEqualTo(r2.hashCode());
        }

        @Test
        @DisplayName("Should not be equal with different receiver")
        void notEqualDifferentReceiver() {
            UUID sender = UUID.randomUUID();

            FriendRequest r1 = new FriendRequest(sender, "S", UUID.randomUUID(), 1000L);
            FriendRequest r2 = new FriendRequest(sender, "S", UUID.randomUUID(), 1000L);

            assertThat(r1).isNotEqualTo(r2);
        }

        @Test
        @DisplayName("Should not be equal with different timestamp")
        void notEqualDifferentTimestamp() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();

            FriendRequest r1 = new FriendRequest(sender, "S", receiver, 1000L);
            FriendRequest r2 = new FriendRequest(sender, "S", receiver, 2000L);

            assertThat(r1).isNotEqualTo(r2);
        }

        @Test
        @DisplayName("Should not be equal with different sender name")
        void notEqualDifferentSenderName() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();

            FriendRequest r1 = new FriendRequest(sender, "Name1", receiver, 1000L);
            FriendRequest r2 = new FriendRequest(sender, "Name2", receiver, 1000L);

            assertThat(r1).isNotEqualTo(r2);
        }
    }

    @Nested
    @DisplayName("ToString")
    class ToStringTests {

        @Test
        @DisplayName("Should include all fields in toString")
        void toStringIncludesFields() {
            UUID sender = UUID.randomUUID();
            UUID receiver = UUID.randomUUID();

            FriendRequest request = new FriendRequest(sender, "TestSender", receiver, 12345L);

            String str = request.toString();

            assertThat(str).contains(sender.toString());
            assertThat(str).contains("TestSender");
            assertThat(str).contains(receiver.toString());
            assertThat(str).contains("12345");
        }
    }

    @Nested
    @DisplayName("Expiration Edge Cases")
    class ExpirationEdgeCases {

        @Test
        @DisplayName("Should handle zero timeout")
        void zeroTimeout() {
            FriendRequest request = FriendRequest.create(UUID.randomUUID(), "S", UUID.randomUUID(), NOW);

            assertThat(request.isExpired(0, NOW)).isFalse();
            assertThat(request.isExpired(0, NOW + 1)).isTrue();
        }

        @Test
        @DisplayName("Should handle very large timeout")
        void largeTimeout() {
            long oldTimestamp = NOW - 3_600_000;
            FriendRequest request = new FriendRequest(
                    UUID.randomUUID(), "S", UUID.randomUUID(), oldTimestamp);

            // 2 hour timeout
            boolean expired = request.isExpired(7200, NOW);

            assertThat(expired).isFalse();
        }
    }
}
