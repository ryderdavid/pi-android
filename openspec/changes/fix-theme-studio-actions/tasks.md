# Tasks

## 1. Reachable actions

- [ ] 1.1 Make the settings area take the remaining height and scroll (D1). Verify on the Fold8 cover display that Cancel and the save action are visible without scrolling (the JVM tests have no Compose layout harness).

## 2. Save label

- [x] 2.1 Pass Auto-Switch into the sheet and label the save action by its effect (D2), in English and Chinese. Unit-test the label choice.

## 3. Studio mode

- [x] 3.1 Skip the `theme` engine sync when the engine is on the Mac (D3); keep it for local engines. Unit-test the decision.

## 4. Verify

- [x] 4.1 Run the four static checks and `./gradlew :app:testDebugUnitTest`; validate the change strictly.
- [ ] 4.2 On the Fold8 (cover and inner display): open Theme Studio, see both actions, save Solarized Dark as fixed and as Night theme, and cancel a preview. Record results.
