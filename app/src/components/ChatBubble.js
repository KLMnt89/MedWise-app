import { StyleSheet, Text, View } from 'react-native';
import Icon from './Icon';
import { CATEGORY_ICON } from '../constants/icons';
import { colors, radii, type } from '../theme';

const SOURCE = { EXA: 'AI with web search', GEMINI: 'AI', LOCAL_FALLBACK: 'From your log', SAFETY: 'Safety message' };

/** AI answers sometimes contain Markdown; show it as plain text instead of stray symbols. */
function plain(content) {
  return String(content ?? '')
    .replace(/\*\*(.+?)\*\*/g, '$1')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/^[*-]\s+/gm, '• ');
}

export default function ChatBubble({ role, content, source }) {
  const isUser = String(role).toLowerCase() === 'user';
  return (
    <View style={[styles.row, isUser && styles.rowUser]}>
      {!isUser ? (
        <View style={styles.avatar}>
          <Icon {...CATEGORY_ICON.assistant} size={14} color={colors.assistantDark} />
        </View>
      ) : null}
      <View style={[styles.bubble, isUser ? styles.bubbleUser : styles.bubbleAi, source === 'SAFETY' && styles.bubbleSafety]}>
        <Text style={styles.text} selectable>
          {isUser ? content : plain(content)}
        </Text>
        {!isUser && SOURCE[source] ? <Text style={styles.source}>{SOURCE[source]}</Text> : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: 8,
  },
  rowUser: {
    justifyContent: 'flex-end',
  },
  avatar: {
    width: 28,
    height: 28,
    borderRadius: 14,
    backgroundColor: colors.assistantSoft,
    alignItems: 'center',
    justifyContent: 'center',
  },
  bubble: {
    maxWidth: '82%',
    paddingHorizontal: 14,
    paddingVertical: 10,
    borderRadius: radii.lg,
  },
  bubbleAi: {
    backgroundColor: colors.surface,
    borderBottomLeftRadius: 4,
  },
  bubbleUser: {
    backgroundColor: '#1D4FD0',
    borderBottomRightRadius: 4,
  },
  bubbleSafety: {
    backgroundColor: colors.dangerSoft,
    borderWidth: 1,
    borderColor: colors.blood,
  },
  text: {
    ...type.body,
    lineHeight: 22,
    color: colors.textPrimary,
  },
  source: {
    marginTop: 6,
    ...type.caption,
    color: colors.textMuted,
  },
});
