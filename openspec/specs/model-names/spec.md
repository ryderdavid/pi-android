# model-names Specification

## Purpose

Short, distinct model names and provider icons in the message box and the chat model picker.

## Requirements

### Requirement: Short model name in the message box
The message box SHALL show the current model as one provider icon and a short name, without the raw model id.

#### Scenario: A Claude model through Anthropic
- **WHEN** the current model is `claude-opus-5-6` through Anthropic
- **THEN** the pill shows the Anthropic icon and `Opus 5.6`

#### Scenario: The icon already names the family
- **WHEN** the current model is GPT-6.2 Astra through OpenAI
- **THEN** the pill shows the OpenAI icon and `6.2 Astra`

#### Scenario: Through a router
- **WHEN** the current model is GPT-6.2 Astra through OpenRouter
- **THEN** the pill shows the OpenRouter icon and `GPT-6.2 Astra`

#### Scenario: Unknown provider
- **WHEN** the provider has no icon of its own
- **THEN** a server icon is shown

#### Scenario: Screen reader
- **WHEN** a screen reader reaches the pill
- **THEN** it reads the full model name and the provider

### Requirement: Short thinking level in the message box
The pill SHALL show the thinking level as off, min, low, med, high, xhigh or max.

#### Scenario: Medium
- **WHEN** the thinking level is medium
- **THEN** the pill shows `med` and a screen reader reads `medium`

### Requirement: Short names stay distinct
Two models of one provider with different display names SHALL NOT be shown under the same short name.

#### Scenario: Two builds of one model
- **WHEN** a provider lists `Qwen3.6 35B A3B NVFP4 MTP` and `Qwen3.6 35B A3B Unsloth NVFP4 MTP`
- **THEN** the second keeps `Unsloth` in its short name

### Requirement: Same names in the chat's model picker
The chat's model picker SHALL show each model's maker icon, with the serving service's icon at its corner when that is another one, its short name with the family, and its full id.

#### Scenario: Finding a model by its full name
- **WHEN** the owner searches for a word that the short name leaves out
- **THEN** the model is still found
