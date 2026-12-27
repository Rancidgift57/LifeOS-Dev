// Package engine evaluates LifeOS automation rules. It is pure: it stores nothing
// and performs no actions, so Kotlin stays the only owner of the database.
// The exported API uses only strings and errors so that gomobile can bind it.
package engine

import (
	"encoding/json"
	"errors"
	"fmt"
	"strings"
)

// Rule mirrors the fields of the Android rules table.
type Rule struct {
	ID           string `json:"id"`
	Trigger      string `json:"trigger"`
	ContainsText string `json:"containsText"`
	Action       string `json:"action"`
	ActionText   string `json:"actionText"`
	Enabled      bool   `json:"enabled"`
}

// Event is something that happened in the app.
type Event struct {
	Type    string `json:"type"`
	Subject string `json:"subject"`
}

// Action is a request for Kotlin to carry out.
type Action struct {
	RuleID string `json:"ruleId"`
	Kind   string `json:"kind"`
	Text   string `json:"text"`
}

// allowed is the complete list of actions the engine can ever request.
var allowed = map[string]bool{"CREATE_TASK": true, "NOTIFY": true}

// ErrInvalidInput marks input that cannot be processed, so retrying is pointless.
var ErrInvalidInput = errors.New("invalid input")

func matches(r Rule, e Event) bool {
	return r.Enabled && r.Trigger == e.Type &&
		strings.Contains(strings.ToLower(e.Subject), strings.ToLower(strings.TrimSpace(r.ContainsText)))
}

// Evaluate takes a JSON array of rules and a JSON event and returns a JSON array of actions.
func Evaluate(rulesJSON, eventJSON string) (string, error) {
	var rules []Rule
	if err := json.Unmarshal([]byte(rulesJSON), &rules); err != nil {
		return "", fmt.Errorf("%w: rules: %v", ErrInvalidInput, err)
	}
	var event Event
	if err := json.Unmarshal([]byte(eventJSON), &event); err != nil {
		return "", fmt.Errorf("%w: event: %v", ErrInvalidInput, err)
	}
	if event.Type == "" {
		return "", fmt.Errorf("%w: event type is empty", ErrInvalidInput)
	}

	actions := []Action{} // encodes as [] rather than null
	for _, r := range rules {
		if !matches(r, event) {
			continue
		}
		if !allowed[r.Action] {
			return "", fmt.Errorf("%w: action %q is not allowed", ErrInvalidInput, r.Action)
		}
		actions = append(actions, Action{RuleID: r.ID, Kind: r.Action, Text: r.ActionText})
	}
	out, err := json.Marshal(actions)
	if err != nil {
		return "", fmt.Errorf("encode actions: %w", err)
	}
	return string(out), nil
}
