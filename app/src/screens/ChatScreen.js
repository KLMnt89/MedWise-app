import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Keyboard, KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { IconButton } from '../components/Buttons';
import ChatBubble from '../components/ChatBubble';
import Icon from '../components/Icon';
import Notice from '../components/Notice';
import { Input } from '../components/ScanForm';
import { TAB_BAR_SPACE } from '../components/Screen';
import ScreenHeader from '../components/ScreenHeader';
import { clearChat, getChatHistory, sendChatMessage } from '../api/client';
import { useLoad } from '../hooks/useLoad';
import { confirm } from '../utils/confirm';
import { buttonGradients, colors, MAX_WIDTH, radii, spacing, type } from '../theme';

const SUGGESTIONS = [
  'What should I pay attention to today?',
  'Explain my last blood report',
  'What should I ask my doctor?',
];

function useKeyboardVisible() {
  const [visible, setVisible] = useState(false);
  useEffect(() => {
    const show = Keyboard.addListener('keyboardDidShow', () => setVisible(true));
    const hide = Keyboard.addListener('keyboardDidHide', () => setVisible(false));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);
  return visible;
}

export default function ChatScreen() {
  const insets = useSafeAreaInsets();
  const keyboard = useKeyboardVisible();
  const { data: messages, setData: setMessages, error: loadError, loading, reload } = useLoad(getChatHistory);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(null);
  const scrollRef = useRef(null);

  const scrollToEnd = useCallback(() => scrollRef.current?.scrollToEnd({ animated: true }), []);

  const send = async (text) => {
    const content = text.trim();
    if (!content || sending || !messages) return;
    const local = { id: `local-${Date.now()}`, role: 'USER', content };
    setDraft('');
    setError(null);
    setSending(true);
    setMessages((current) => [...current, local]);
    try {
      const reply = await sendChatMessage(content);
      setMessages((current) => [...current, reply]);
    } catch (err) {
      // the connection may have dropped after the server saved the message, so look before offering to resend
      const copies = (list) => list.filter((message) => message.role === 'USER' && message.content === content).length;
      const history = await getChatHistory().catch(() => null);
      if (history && copies(history) > copies(messages)) {
        setMessages(history);
        if (history.at(-1).role === 'USER') setError({ title: 'No answer yet', body: 'Your message was sent. Open the chat again in a moment.' });
      } else {
        // give the text back so it can be sent again
        setMessages((current) => current.filter((message) => message !== local));
        setDraft((current) => current || content);
        setError({ title: 'Message not sent', body: err.message });
      }
    }
    setSending(false);
  };

  const clear = async () => {
    if (!(await confirm('Clear this chat?', 'All messages are deleted. This cannot be undone.', 'Clear'))) return;
    try {
      await clearChat();
      setMessages([]);
      setError(null);
    } catch (err) {
      setError({ title: 'Chat not cleared', body: err.message });
    }
  };

  const onKeyPress = (event) => {
    // on a computer Enter sends and Shift+Enter adds a line; on phones Enter adds a line
    if (Platform.OS === 'web' && event.nativeEvent.key === 'Enter' && !event.nativeEvent.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      send(draft);
    }
  };

  const canSend = Boolean(draft.trim()) && !sending && Boolean(messages);

  return (
    <KeyboardAvoidingView style={styles.screen} behavior="padding">
      <View style={[styles.column, styles.header, { paddingTop: insets.top + spacing.xl }]}>
        <View style={styles.headerText}>
          <ScreenHeader title="Assistant" subtitle="Answers use what you logged" />
        </View>
        {messages?.length ? <IconButton icon="trash-2" label="Clear chat" onPress={clear} disabled={sending} /> : null}
      </View>

      <ScrollView
        ref={scrollRef}
        style={styles.list}
        contentContainerStyle={styles.listContent}
        onContentSizeChange={scrollToEnd}
        keyboardShouldPersistTaps="handled"
      >
        <View role="main" style={[styles.column, styles.messages]} accessibilityLiveRegion="polite">
          {loading ? <ActivityIndicator color={colors.assistantDark} accessibilityLabel="Loading" /> : null}
          {loadError ? <Notice tone="error" title="Can't load the chat" body={loadError} actionLabel="Try again" onAction={reload} /> : null}
          {messages && !messages.length ? (
            <>
              <Text style={styles.hint}>Try one of these:</Text>
              {SUGGESTIONS.map((suggestion) => (
                <Pressable
                  key={suggestion}
                  accessibilityRole="button"
                  onPress={() => send(suggestion)}
                  style={({ pressed }) => [styles.suggestion, { opacity: pressed ? 0.7 : 1 }]}
                >
                  <Text style={styles.suggestionText}>{suggestion}</Text>
                </Pressable>
              ))}
            </>
          ) : null}
          {messages?.map((message) => (
            <ChatBubble key={message.id} role={message.role} content={message.content} source={message.source} />
          ))}
          {sending ? (
            <View style={styles.typing}>
              <ActivityIndicator size="small" color={colors.assistantDark} />
              <Text style={styles.hint}>Thinking…</Text>
            </View>
          ) : null}
          {error ? <Notice tone="error" title={error.title} body={error.body} /> : null}
        </View>
      </ScrollView>

      <View
        style={[
          styles.column,
          styles.footer,
          { paddingBottom: keyboard ? spacing.md : insets.bottom + TAB_BAR_SPACE },
        ]}
      >
        <View style={styles.inputRow}>
          <Input
            accessibilityLabel="Message"
            value={draft}
            onChangeText={setDraft}
            onKeyPress={onKeyPress}
            placeholder="Ask about your log"
            maxLength={2000}
            multiline
            rows={1}
            style={styles.input}
          />
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Send"
            onPress={() => send(draft)}
            disabled={!canSend}
            style={({ pressed }) => [styles.send, { opacity: !canSend ? 0.45 : pressed ? 0.8 : 1 }]}
          >
            <Icon name="arrow-up" size={22} />
          </Pressable>
        </View>
        <Text style={styles.safety}>Not for emergencies. Call your local emergency number.</Text>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    backgroundColor: colors.background,
  },
  column: {
    width: '100%',
    maxWidth: MAX_WIDTH,
    alignSelf: 'center',
    paddingHorizontal: spacing.xl,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingBottom: spacing.md,
  },
  headerText: {
    flex: 1,
  },
  list: {
    flex: 1,
  },
  listContent: {
    paddingVertical: spacing.sm,
  },
  messages: {
    gap: 14,
  },
  hint: {
    ...type.body,
    color: colors.textSecondary,
  },
  suggestion: {
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radii.md,
    padding: 14,
  },
  suggestionText: {
    ...type.body,
    color: colors.textPrimary,
  },
  typing: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  footer: {
    paddingTop: spacing.sm,
    gap: 6,
  },
  inputRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: 10,
  },
  input: {
    flex: 1,
    maxHeight: 120,
  },
  send: {
    width: 50,
    height: 50,
    borderRadius: 25,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: buttonGradients.assistant[0],
  },
  safety: {
    ...type.caption,
    textAlign: 'center',
    color: colors.textMuted,
  },
});
