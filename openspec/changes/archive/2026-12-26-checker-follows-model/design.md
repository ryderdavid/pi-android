## Context

Read in Rakazo 0.41.0. The checker is the account's model role `approval` (`models/role`, `models/setRole`); without a choice it is the first local model. A run reads it at its first check, and again when it goes on after an approval. Rakazo names a review model for each provider.

## Decisions

- **D1 The daemon keeps them together.** It already sets the agent's model. After each change, and at every snapshot and poll, it compares the checker with the model and corrects it. This covers a model chosen in Rakazo and a restart.
- **D2 Which checker.** Rakazo's own review model of the provider: Claude Haiku 5.5, GPT-6 Luna. For any other provider, the model he uses.
- **D3 Local is the absence of a choice.** Back on the Mac the choice is removed, which makes Rakazo use Qwen.
- **D4 Only its own choice.** What the daemon set is kept in `agent-checker.json`. Any other checker was chosen by somebody and stays.
- **D5 Before the message.** The checker is set after the model and before the message is sent. If that fails the message still goes: Qwen checks, or Rakazo asks. It is tried again later.
- **D6 One account, one checker.** Rakazo's other agents are checked by the same model. While Cpt. Barnacles is in the cloud, a check for another agent goes there as well.

## Component inventory

Nothing is drawn.
