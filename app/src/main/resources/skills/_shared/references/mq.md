# Message queue interview focus (model + reliability + mainstream MQ comparison)

## Message Model
- Queue: A message can only be consumed by one consumer and deleted after consumption.
- Subscriptions (Topic): One message can be consumed by multiple subscribers and consumption is independent.
- Consumer Group: Consumer Group: competing consumption within the same group, broadcasting consumption between groups.
- Message sequence: Global Order vs partition ordered (the same key route to the same Partition).

## Send semantics
- At most once: most likely to throw news, with the highest performance, and with the application of the scene (monitoring indicators) allowed for loss.
- At least once: Possible repetition, requiring consumer end-end syntax, is the default semantic of most MQs.
- Exactly Once: Information about Kafka + Producer, RocketMQ.
- Consumption, etc.: Unique weighting (redis/database only), operational state of the business judgement.

## Reliability assurance
- Production end confirmed: Kafka `acks=all`The user has a number of links to the website, and the video is available on the website.
- Consumer End Confirmation: Manual ACK (avoid automatic confirmation of failed disposal messages).
- Messages are persistent: disk sustainability (Kafka log section, RocketMQ Limited Log), copy mechanism.
- Dead letter queue (DLQ): After consumption is retested to the maximum limit, it is transferred to dead letter and is manually intervened.

## Consumption backlog disposal
- Reasons for backlog: Consumers are busy, processing slow (downstream reliance on overtime), breaking traffic.
- Emergency response: emergency consumer outreach, temporary consumer bypassing slow logic before landing, downgraded messages.
- Long-term prevention: safety expansion is ensured by consumer surveillance alerts (Lag thresholds), capacity estimation, consumption charges, etc.
- Peak filling: MQ as buffer layer, upstream fast-entry, downstream uniform consumption, and protection of downstream systems.

## Main MQ Contrast
- Kafka: High-stoking, sequenced disk writing, zero copy, appropriate log/ event stream, Pull mode.
- RocketMQ: News about the business, late news, message filtering (Tag/SQL92), apparel for electric-power-market finance, Push/Pull.
- RabbitMQ: AMQP protocol, route flexibility (Exchange type rich), fit for task distribution, Push mode.
- Alternative dimensions: throughput, delay, reliability of messages, sequencing, complexity of transport, community ecology.

## Centrer Structure
- Kafka: Broker + Topic + Particion + Replica, Leader-Follower ISR.
- RocketMQ: Name Server + Broker + Committee Log + ConsumeQuee, High Performance Order.
- Division/television design: parallelity of partition number impacts, relocation and rebalancing of zoning, consumer group changes.

## Interview trail template
- How can we handle the backlog of over 1 million messages? How long can we recover?
- How do you ensure that the message remains undiscovered, unheated, and orderly? How do you do your project?
- How did Kafka and RocketMQ choose in your project? What features did you use?
- What about the consumer during the Rebalance period? Will it lead to repeated consumption?
