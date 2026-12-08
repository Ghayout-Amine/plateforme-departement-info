// Assistant PGDI (agent IA n°1) : chat du widget flottant (POST /api/ai/chat)

export type ChatRole = 'user' | 'assistant';

export interface ChatTurn {
  role: ChatRole;
  content: string;
}

export interface AssistantChatRequest {
  message: string;
  history: ChatTurn[];
}

export interface AssistantChatResponse {
  reply: string;
  toolsUsed: string[];
  model: string | null;
}

export interface AssistantProfile {
  role: string;
  configured: boolean;
  suggestions: string[];
  capabilities: string[];
}

/** Message affiché dans le widget. */
export interface ChatEntry {
  id: number;
  role: ChatRole;
  content: string;
  toolsUsed?: string[];
  error?: boolean;
}
