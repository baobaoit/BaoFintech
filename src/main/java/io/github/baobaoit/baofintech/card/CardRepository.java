package io.github.baobaoit.baofintech.card;

import java.util.Optional;

/** What the card function needs from storage. */
interface CardRepository {

    Optional<Card> find(CardToken token);
}
