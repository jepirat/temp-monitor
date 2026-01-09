import React, { useState, useEffect, useRef } from 'react';
import { 
  StyleSheet, 
  Text, 
  View, 
  TouchableOpacity, 
  ScrollView,
  Alert,
  Platform,
  PermissionsAndroid,
  AppState
} from 'react-native';
import RNBluetoothClassic from 'react-native-bluetooth-classic';
import { Audio } from 'expo-av';
import * as Notifications from 'expo-notifications';
import { activateKeepAwakeAsync, deactivateKeepAwake } from 'expo-keep-awake';

// Настройка обработчика уведомлений
Notifications.setNotificationHandler({
  handleNotification: async () => ({
    shouldShowAlert: true,
    shouldPlaySound: true,
    shouldSetBadge: false,
  }),
});

export default function App() {
  const [isScanning, setIsScanning] = useState(false);
  const [connectedDevice, setConnectedDevice] = useState(null);
  const [temperature, setTemperature] = useState(null);
  const [temperatureHistory, setTemperatureHistory] = useState([]);
  const [maxTemp, setMaxTemp] = useState(30);
  const soundRef = useRef(null);
  const lastAlertTimeRef = useRef(0);
  const [appState, setAppState] = useState(AppState.currentState);
  const [isBackground, setIsBackground] = useState(false);

  // Мониторинг состояния приложения
  useEffect(() => {
    const subscription = AppState.addEventListener('change', nextAppState => {
      console.log('📱 AppState изменился:', appState, '->', nextAppState);
      
      if (appState.match(/active/) && nextAppState.match(/inactive|background/)) {
        setIsBackground(true);
        console.log('⚠️ Приложение ушло в фон - JavaScript может не выполняться!');
        
        // Показываем уведомление что приложение в фоне
        if (connectedDevice) {
          Notifications.scheduleNotificationAsync({
            content: {
              title: '⚠️ Внимание',
              body: 'Приложение в фоне. Для работы звука держите экран включенным!',
              sound: 'default',
              priority: Notifications.AndroidNotificationPriority.HIGH,
            },
            trigger: null,
          });
        }
      } else if (appState.match(/inactive|background/) && nextAppState === 'active') {
        setIsBackground(false);
        console.log('✅ Приложение вернулось на передний план');
      }
      
      setAppState(nextAppState);
    });

    return () => {
      subscription.remove();
    };
  }, [appState, connectedDevice]);

  // Инициализация аудио и уведомлений
  useEffect(() => {
    const initializeApp = async () => {
      // Настройка режима аудио для работы в фоне
      await Audio.setAudioModeAsync({
        allowsRecordingIOS: false,
        staysActiveInBackground: true,
        playsInSilentModeIOS: true,
        shouldDuckAndroid: true,
        playThroughEarpieceAndroid: false,
      });

      // Запрос разрешений на уведомления
      const { status } = await Notifications.requestPermissionsAsync();
      if (status !== 'granted') {
        Alert.alert('Внимание', 'Разрешите уведомления для работы предупреждений');
      }

      // Создаём канал уведомлений для Android
      if (Platform.OS === 'android') {
        await Notifications.setNotificationChannelAsync('temperature-monitor', {
          name: 'Мониторинг температуры',
          importance: Notifications.AndroidImportance.MAX,
          sound: 'default',
          vibrationPattern: [0, 250, 250, 250],
          lightColor: '#FF0000',
        });

        // Создаём постоянное уведомление для foreground service
        await Notifications.setNotificationChannelAsync('foreground-service', {
          name: 'Работа в фоне',
          importance: Notifications.AndroidImportance.LOW,
          sound: null,
          vibrationPattern: null,
        });
      }

      // Загрузка звука
      try {
        const { sound } = await Audio.Sound.createAsync(
          require('./assets/beep-high.wav'),
          { shouldPlay: false }
        );
        soundRef.current = sound;
      } catch (error) {
        console.error('Ошибка загрузки звука:', error);
      }

      // Активируем режим "не засыпать"
      await activateKeepAwakeAsync();
    };

    initializeApp();

    // Очистка при размонтировании
    return () => {
      if (soundRef.current) {
        soundRef.current.unloadAsync();
      }
      deactivateKeepAwake();
    };
  }, []);

  // Запрос разрешений
  const requestPermissions = async () => {
    if (Platform.OS === 'android') {
      const granted = await PermissionsAndroid.requestMultiple([
        PermissionsAndroid.PERMISSIONS.BLUETOOTH_SCAN,
        PermissionsAndroid.PERMISSIONS.BLUETOOTH_CONNECT,
        PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION,
      ]);
      
      return Object.values(granted).every(
        permission => permission === PermissionsAndroid.RESULTS.GRANTED
      );
    }
    return true;
  };

  // Сканирование устройств
  const scanDevices = async () => {
    const hasPermissions = await requestPermissions();
    if (!hasPermissions) {
      Alert.alert('Ошибка', 'Нужны разрешения для Bluetooth');
      return;
    }

    try {
      setIsScanning(true);
      
      // Получаем список спаренных устройств
      const paired = await RNBluetoothClassic.getBondedDevices();
      console.log('Спаренные устройства:', paired);
      
      // Ищем HC-05
      const hc05 = paired.find(device => 
        device.name && device.name.includes('HC-05')
      );
      
      if (hc05) {
        console.log('Найден HC-05:', hc05);
        connectToDevice(hc05);
      } else {
        Alert.alert(
          'HC-05 не найден', 
          'Убедитесь что HC-05 спарен в настройках Bluetooth (PIN: 1234)'
        );
      }
      
      setIsScanning(false);
    } catch (error) {
      console.error('Ошибка сканирования:', error);
      Alert.alert('Ошибка', 'Не удалось найти устройства');
      setIsScanning(false);
    }
  };

  // Подключение к устройству
  const connectToDevice = async (device) => {
    try {
      const connected = await device.connect();
      setConnectedDevice(connected);
      Alert.alert('Успех', 'Подключено к HC-05!');
      
      // Создаём постоянное уведомление для работы в фоне
      if (Platform.OS === 'android') {
        await Notifications.scheduleNotificationAsync({
          content: {
            title: '🌡️ Мониторинг температуры',
            body: 'Приложение работает в фоне и отслеживает температуру',
            sound: null,
            priority: Notifications.AndroidNotificationPriority.LOW,
            sticky: true,
            ongoing: true,
          },
          trigger: null,
          identifier: 'foreground-service-notification',
        });
      }
      
      // Начинаем слушать данные
      startListening(connected);
    } catch (error) {
      console.error('Ошибка подключения:', error);
      Alert.alert('Ошибка', 'Не удалось подключиться: ' + error.message);
    }
  };

  // Чтение данных
  const startListening = (device) => {
    let buffer = '';
    
    // Подписываемся на данные
    device.onDataReceived((data) => {
      buffer += data.data;
      
      // Ищем полную строку (заканчивается на \n)
      const lines = buffer.split('\n');
      buffer = lines.pop(); // Оставляем неполную строку в буфере
      
      lines.forEach(line => {
        if (line.trim()) {
          console.log('📥 Получены данные:', line);
        }
        
        // Парсим температуру: "Temperature for the device 1 (index 0) is: 31.50 C"
        const match = line.match(/is:\s*([\d.]+)\s*C/);
        if (match) {
          const temp = parseFloat(match[1]);
          console.log('🌡️ Температура:', temp);
          
          setTemperature(temp);
          
          setTemperatureHistory(prev => [
            { time: new Date().toLocaleTimeString(), temp: temp.toFixed(2) },
            ...prev.slice(0, 19)
          ]);
        }
      });
    });
  };

  // Отключение
  const disconnect = async () => {
    if (connectedDevice) {
      try {
        await connectedDevice.disconnect();
        setConnectedDevice(null);
        setTemperature(null);
        
        // Удаляем постоянное уведомление
        if (Platform.OS === 'android') {
          await Notifications.dismissNotificationAsync('foreground-service-notification');
        }
        
        Alert.alert('Отключено', 'Устройство отключено');
      } catch (error) {
        console.error('Ошибка отключения:', error);
      }
    }
  };

  // Проверка превышения температуры
  useEffect(() => {
    const checkTemperature = async () => {
      if (temperature && temperature > maxTemp) {
        const now = Date.now();
        // Ограничиваем частоту предупреждений (не чаще 1 раза в 10 секунд)
        if (now - lastAlertTimeRef.current > 10000) {
          lastAlertTimeRef.current = now;
          
          console.log('🔥 ПРЕВЫШЕНИЕ ТЕМПЕРАТУРЫ!', temperature);
          
          // Воспроизводим звук
          if (soundRef.current) {
            try {
              await soundRef.current.setPositionAsync(0);
              await soundRef.current.playAsync();
            } catch (error) {
              console.error('Ошибка воспроизведения звука:', error);
            }
          }

          // Отправляем локальное уведомление с высоким приоритетом
          await Notifications.scheduleNotificationAsync({
            content: {
              title: '🔥 ПРЕВЫШЕНИЕ ТЕМПЕРАТУРЫ!',
              body: `Температура: ${temperature.toFixed(2)}°C (порог: ${maxTemp}°C)`,
              sound: 'default',
              priority: Notifications.AndroidNotificationPriority.MAX,
              vibrate: [0, 250, 250, 250],
              categoryIdentifier: 'temperature-alert',
            },
            trigger: null, // Показать немедленно
          });

          // Показываем Alert только если приложение на переднем плане
          Alert.alert(
            '🔥 ВНИМАНИЕ!',
            `Температура превысила ${maxTemp}°C!\nТекущая: ${temperature}°C`,
            [{ text: 'OK' }],
            { cancelable: true }
          );
        }
      }
    };

    checkTemperature();
  }, [temperature, maxTemp]);

  return (
    <View style={styles.container}>
      <Text style={styles.title}>🌡️ Температурный Монитор</Text>
      
      {/* Предупреждение о фоновом режиме */}
      {isBackground && connectedDevice && (
        <View style={styles.warningCard}>
          <Text style={styles.warningTitle}>⚠️ ПРИЛОЖЕНИЕ В ФОНЕ</Text>
          <Text style={styles.warningText}>
            Звук может не работать!{'\n'}
            Держите экран включенным для надежной работы
          </Text>
        </View>
      )}
      
      {/* Инструкция при подключении */}
      {connectedDevice && !isBackground && (
        <View style={styles.infoCard}>
          <Text style={styles.infoTitle}>💡 Для работы в фоне:</Text>
          <Text style={styles.infoText}>
            • Держите приложение открытым{'\n'}
            • Не выключайте экран{'\n'}
            • Можете уменьшить яркость
          </Text>
        </View>
      )}
      
      <View style={styles.tempCard}>
        <Text style={styles.tempLabel}>Текущая температура</Text>
        <Text style={styles.tempValue}>
          {temperature ? `${temperature.toFixed(2)}°C` : '--'}
        </Text>
      </View>

      <View style={styles.thresholdCard}>
        <Text style={styles.label}>Порог предупреждения: {maxTemp}°C</Text>
        <View style={styles.buttonRow}>
          <TouchableOpacity 
            style={styles.smallButton}
            onPress={() => setMaxTemp(Math.max(0, maxTemp - 1))}
          >
            <Text style={styles.buttonText}>-</Text>
          </TouchableOpacity>
          <TouchableOpacity 
            style={styles.smallButton}
            onPress={() => setMaxTemp(maxTemp + 1)}
          >
            <Text style={styles.buttonText}>+</Text>
          </TouchableOpacity>
        </View>
      </View>

      <ScrollView style={styles.history}>
        <Text style={styles.historyTitle}>История (последние 20):</Text>
        {temperatureHistory.map((item, index) => (
          <Text 
            key={index} 
            style={[
              styles.historyItem,
              parseFloat(item.temp) > maxTemp && styles.historyItemWarning
            ]}
          >
            {item.time}: {item.temp}°C
            {parseFloat(item.temp) > maxTemp && ' 🔥'}
          </Text>
        ))}
      </ScrollView>

      <View style={styles.controls}>
        {!connectedDevice ? (
          <TouchableOpacity 
            style={[styles.button, isScanning && styles.buttonDisabled]}
            onPress={scanDevices}
            disabled={isScanning}
          >
            <Text style={styles.buttonText}>
              {isScanning ? 'Поиск...' : '📱 Подключиться к HC-05'}
            </Text>
          </TouchableOpacity>
        ) : (
          <TouchableOpacity 
            style={[styles.button, styles.buttonDanger]}
            onPress={disconnect}
          >
            <Text style={styles.buttonText}>❌ Отключиться</Text>
          </TouchableOpacity>
        )}
      </View>

      <Text style={styles.info}>
        {connectedDevice ? '✅ Подключено' : '⚪ Не подключено'}
      </Text>
      
      <Text style={styles.note}>
        Примечание: Сначала спарьте HC-05 в настройках Bluetooth{'\n'}
        (PIN: 1234)
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: '#1a1a2e',
    padding: 20,
    paddingTop: 60,
  },
  title: {
    fontSize: 28,
    fontWeight: 'bold',
    color: '#fff',
    textAlign: 'center',
    marginBottom: 20,
  },
  tempCard: {
    backgroundColor: '#16213e',
    borderRadius: 20,
    padding: 30,
    marginBottom: 20,
    alignItems: 'center',
    borderWidth: 2,
    borderColor: '#0f3460',
  },
  tempLabel: {
    fontSize: 16,
    color: '#94a3b8',
    marginBottom: 10,
  },
  tempValue: {
    fontSize: 64,
    fontWeight: 'bold',
    color: '#00d4ff',
  },
  thresholdCard: {
    backgroundColor: '#16213e',
    borderRadius: 15,
    padding: 20,
    marginBottom: 20,
  },
  label: {
    fontSize: 16,
    color: '#94a3b8',
    marginBottom: 10,
    textAlign: 'center',
  },
  buttonRow: {
    flexDirection: 'row',
    justifyContent: 'center',
    gap: 20,
  },
  smallButton: {
    backgroundColor: '#0f3460',
    width: 60,
    height: 60,
    borderRadius: 30,
    justifyContent: 'center',
    alignItems: 'center',
  },
  history: {
    flex: 1,
    backgroundColor: '#16213e',
    borderRadius: 15,
    padding: 15,
    marginBottom: 20,
  },
  historyTitle: {
    fontSize: 18,
    fontWeight: 'bold',
    color: '#fff',
    marginBottom: 10,
  },
  historyItem: {
    fontSize: 14,
    color: '#94a3b8',
    paddingVertical: 5,
  },
  historyItemWarning: {
    color: '#ff6b6b',
    fontWeight: 'bold',
  },
  controls: {
    marginBottom: 10,
  },
  button: {
    backgroundColor: '#00d4ff',
    padding: 20,
    borderRadius: 15,
    alignItems: 'center',
  },
  buttonDisabled: {
    backgroundColor: '#666',
  },
  buttonDanger: {
    backgroundColor: '#e74c3c',
  },
  buttonText: {
    color: '#fff',
    fontSize: 18,
    fontWeight: 'bold',
  },
  info: {
    textAlign: 'center',
    color: '#94a3b8',
    fontSize: 14,
    marginBottom: 5,
  },
  note: {
    textAlign: 'center',
    color: '#64748b',
    fontSize: 12,
  },
  warningCard: {
    backgroundColor: '#ff6b6b',
    borderRadius: 15,
    padding: 15,
    marginBottom: 15,
    alignItems: 'center',
  },
  warningTitle: {
    fontSize: 18,
    fontWeight: 'bold',
    color: '#fff',
    marginBottom: 5,
  },
  warningText: {
    fontSize: 14,
    color: '#fff',
    textAlign: 'center',
  },
  infoCard: {
    backgroundColor: '#0f3460',
    borderRadius: 15,
    padding: 15,
    marginBottom: 15,
  },
  infoTitle: {
    fontSize: 16,
    fontWeight: 'bold',
    color: '#00d4ff',
    marginBottom: 8,
  },
  infoText: {
    fontSize: 14,
    color: '#94a3b8',
    lineHeight: 20,
  },
});
