import { useCallback, useEffect, useState } from 'react';
import { BackHandler, Platform, StyleSheet, View } from 'react-native';
import BottomTabBar from '../components/BottomTabBar';
import HomeScreen from '../screens/HomeScreen';
import HistoryScreen from '../screens/HistoryScreen';
import ChatScreen from '../screens/ChatScreen';
import ProfileScreen from '../screens/ProfileScreen';
import ScanMedicineScreen from '../screens/ScanMedicineScreen';
import ScanBloodScreen from '../screens/ScanBloodScreen';
import CheckWaterScreen from '../screens/CheckWaterScreen';
import SummaryScreen from '../screens/SummaryScreen';
import { colors } from '../theme';

const TABS = { home: HomeScreen, history: HistoryScreen, chat: ChatScreen, profile: ProfileScreen };
const PAGES = { medicine: ScanMedicineScreen, blood: ScanBloodScreen, water: CheckWaterScreen, summary: SummaryScreen };

const isWeb = Platform.OS === 'web';
const isRoute = (name) => Object.hasOwn(TABS, name) || Object.hasOwn(PAGES, name);

function routeFromUrl() {
  const name = isWeb ? window.location.hash.replace(/^#\/?/, '') : '';
  return isRoute(name) ? name : 'home';
}

/** Tabs plus full-screen pages. The stack makes the Android and browser back buttons work. */
export default function RootNavigator() {
  const [stack, setStack] = useState(() => [routeFromUrl()]);
  const route = stack[stack.length - 1];

  useEffect(() => {
    if (isWeb) {
      const sync = () =>
        setStack((current) => {
          const name = routeFromUrl();
          const open = current.lastIndexOf(name);
          if (open >= 0) return current.slice(0, open + 1);
          return TABS[name] ? [name] : [...current, name];
        });
      window.addEventListener('popstate', sync);
      return () => window.removeEventListener('popstate', sync);
    }
    const subscription = BackHandler.addEventListener('hardwareBackPress', () => {
      if (stack.length === 1 && route === 'home') return false; // let Android close the app
      setStack(stack.length > 1 ? stack.slice(0, -1) : ['home']);
      return true;
    });
    return () => subscription.remove();
  }, [stack, route]);

  const open = useCallback(
    (name) => {
      if (name === route) return;
      if (isWeb) window.history.pushState({ inApp: true }, '', `#/${name}`);
      setStack((current) => (TABS[name] ? [name] : [...current, name]));
    },
    [route]
  );

  const back = useCallback(() => {
    if (isWeb && window.history.state?.inApp) {
      window.history.back();
      return;
    }
    if (isWeb) {
      window.history.replaceState(null, '', '#/home');
      setStack(['home']);
      return;
    }
    setStack((current) => (current.length > 1 ? current.slice(0, -1) : ['home']));
  }, []);

  // A page under another one stays mounted, so going back from the summary still shows the result that led to it.
  // A tab is mounted again, which reloads its data.
  const Tab = TABS[route];
  return (
    <View style={styles.root}>
      {stack.map((name, index) => {
        const Page = PAGES[name];
        const hidden = index < stack.length - 1;
        return Page ? (
          <View key={`${index}-${name}`} style={hidden ? styles.hidden : styles.root} aria-hidden={hidden}>
            <Page onBack={back} onOpen={open} />
          </View>
        ) : null;
      })}
      {Tab ? <Tab onOpen={open} /> : null}
      {Tab ? <BottomTabBar active={route} onChange={open} /> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  hidden: {
    display: 'none',
  },
  root: {
    flex: 1,
    backgroundColor: colors.background,
  },
});
