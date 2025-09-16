# Mamizou - A NeoForge Mod for Creating NPCs Powered by LLM

## Usage

- Right-click an NPC while holding **Mamizou’s Leaf** to create or edit it.
- Supports both OpenAI-compatible APIs and the Coze API.
- NPC skins can be set using:
    - A player's name,
    - A pre-stored skin file located at `./config/mamizou/skins/<example>.png` (enter `<example>.png` as the reference),
      or
    - A URL.
- Right-click an NPC to begin a conversation.

## Notes

- Custom in-game prompts are not supported when using Coze API.
- The task system and voice input features are still under development.
- Retrieving skins by player name could experience significant delays and poor performance in Mainland China.
- The plugin is now designed for NeoForge 1.21.1.