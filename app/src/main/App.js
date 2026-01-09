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
  Vibration
} from 'react-native';
import RNBluetoothClassic from 'react-native-bluetooth-classic';
import { Audio } from 'expo-av';

export default function App() {
  const [isScanning, setIsScanning] = useState(false);
  const [connectedDevice, setConnectedDevice] = useState(null);
  const [temperature, setTemperature] = useState(null);
  const [temperatureHistory, setTemperatureHistory] = useState([]);
  const [maxTemp, setMaxTemp] = useState(30);
  const [minTemp, setMinTemp] = useState(20);
  const [soundEnabled, setSoundEnabled] = useState(true);
  const lastAlertTime = useRef(0);
  const lastTempState = useRef('normal'); // 'normal', 'high', 'low'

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
      // Сначала проверим не подключено ли уже
      const isConnected = await device.isConnected();
      if (isConnected) {
        console.log('Устройство уже подключено, отключаем...');
        await device.disconnect();
        await new Promise(resolve => setTimeout(resolve, 1000));
      }
      
      await device.connect();
      setConnectedDevice(device); // Сохраняем сам device, а не результат connect()
      Alert.alert('Успех', 'Подключено к HC-05!');
      
      // Начинаем слушать данные
      startListening(device);
    } catch (error) {
      console.error('Ошибка подключения:', error);
      Alert.alert('Ошибка', 'Не удалось подключиться: ' + error.message);
    }
  };

  // Чтение данных
  const startListening = async (device) => {
    let buffer = '';
    
    // Подписываемся на события данных
    const subscription = device.onDataReceived((data) => {
      try {
        const received = data.data;
        console.log('📥 Получены данные:', received);
        
        // Парсим температуру сразу из полученных данных
        const match = received.match(/is:\s*([\d.]+)\s*C/);
        if (match) {
          const temp = parseFloat(match[1]);
          console.log('🌡️ Температура:', temp);
          
          setTemperature(temp);
          
          setTemperatureHistory(prev => [
            { time: new Date().toLocaleTimeString(), temp: temp.toFixed(2) },
            ...prev.slice(0, 19)
          ]);
        }
      } catch (error) {
        console.error('❌ Ошибка обработки данных:', error);
      }
    });
    
    // Сохраняем для очистки при отключении
    device._subscription = subscription;
  };

  // Отключение
  const disconnect = async () => {
    if (connectedDevice) {
      try {
        // Очищаем подписку
        if (connectedDevice._subscription) {
          connectedDevice._subscription.remove();
        }
        
        await connectedDevice.disconnect();
        setConnectedDevice(null);
        setTemperature(null);
        Alert.alert('Отключено', 'Устройство отключено');
      } catch (error) {
        console.error('Ошибка отключения:', error);
      }
    }
  };

  // Функция звукового оповещения
  const playAlert = async (type) => {
    if (!soundEnabled) return;
    
    // Вибрация
    if (type === 'high') {
      Vibration.vibrate([0, 500, 200, 500, 200, 500]); // Три длинных сигнала
    } else if (type === 'low') {
      Vibration.vibrate([0, 200, 100, 200]); // Два коротких сигнала
    }
    
    // Звуковой сигнал
    try {
      await Audio.setAudioModeAsync({
        playsInSilentModeIOS: true,
        staysActiveInBackground: false,
        shouldDuckAndroid: true,
      });

      const beepCount = type === 'high' ? 3 : 2;
      const soundFile = type === 'high' 
        ? require('./assets/beep-high.wav')
        : require('./assets/beep-low.wav');
      
      // Воспроизводим несколько раз
      for (let i = 0; i < beepCount; i++) {
        const { sound } = await Audio.Sound.createAsync(
          soundFile,
          { shouldPlay: true, volume: 1.0 }
        );
        
        // Ждем завершения звука
        await new Promise(resolve => setTimeout(resolve, type === 'high' ? 300 : 500));
        await sound.unloadAsync();
        
        // Небольшая пауза между сигналами
        if (i < beepCount - 1) {
          await new Promise(resolve => setTimeout(resolve, 100));
        }
      }
    } catch (error) {
      console.log('⚠️ Звук недоступен:', error.message);
    }
  };

  // Проверка температуры с оповещением
  useEffect(() => {
    if (!temperature || !soundEnabled) return;
    
    const now = Date.now();
    // Не чаще раза в 10 секунд
    if (now - lastAlertTime.current < 10000) return;
    
    let currentState = 'normal';
    let alertMessage = '';
    let alertType = '';
    
    if (temperature > maxTemp) {
      currentState = 'high';
      alertMessage = `🔥 ТЕМПЕРАТУРА ВЫСОКАЯ!\n${temperature.toFixed(2)}°C > ${maxTemp}°C`;
      alertType = 'high';
    } else if (temperature < minTemp) {
      currentState = 'low';
      alertMessage = `❄️ ТЕМПЕРАТУРА НИЗКАЯ!\n${temperature.toFixed(2)}°C < ${minTemp}°C`;
      alertType = 'low';
    }
    
    // Оповещение только при смене состояния
    if (currentState !== lastTempState.current && currentState !== 'normal') {
      lastTempState.current = currentState;
      lastAlertTime.current = now;
      
      playAlert(alertType);
      Alert.alert(
        'ВНИМАНИЕ!',
        alertMessage,
        [{ text: 'OK' }],
        { cancelable: true }
      );
    } else if (currentState === 'normal' && lastTempState.current !== 'normal') {
      // Температура вернулась в норму
      lastTempState.current = 'normal';
    }
  }, [temperature, maxTemp, minTemp, soundEnabled]);

  return (
    <View style={styles.container}>
      <Text style={styles.title}>🌡️ Температурный Монитор</Text>
      
      <View style={styles.tempCard}>
        <Text style={styles.tempLabel}>Текущая температура</Text>
        <Text style={[
          styles.tempValue,
          temperature > maxTemp && styles.tempHigh,
          temperature < minTemp && styles.tempLow
        ]}>
          {temperature ? `${temperature.toFixed(2)}°C` : '--'}
        </Text>
        {temperature > maxTemp && <Text style={styles.warning}>🔥 ВЫСОКАЯ!</Text>}
        {temperature < minTemp && <Text style={styles.warning}>❄️ НИЗКАЯ!</Text>}
      </View>

      {/* Настройки порогов */}
      <View style={styles.thresholdCard}>
        <View style={styles.thresholdRow}>
          <Text style={styles.label}>Макс: {maxTemp}°C</Text>
          <View style={styles.buttonRow}>
            <TouchableOpacity 
              style={styles.smallButton}
              onPress={() => setMaxTemp(Math.max(minTemp + 1, maxTemp - 1))}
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
        
        <View style={styles.thresholdRow}>
          <Text style={styles.label}>Мин: {minTemp}°C</Text>
          <View style={styles.buttonRow}>
            <TouchableOpacity 
              style={styles.smallButton}
              onPress={() => setMinTemp(Math.max(0, minTemp - 1))}
            >
              <Text style={styles.buttonText}>-</Text>
            </TouchableOpacity>
            <TouchableOpacity 
              style={styles.smallButton}
              onPress={() => setMinTemp(Math.min(maxTemp - 1, minTemp + 1))}
            >
              <Text style={styles.buttonText}>+</Text>
            </TouchableOpacity>
          </View>
        </View>
        
        {/* Переключатель звука */}
        <TouchableOpacity 
          style={[styles.soundToggle, soundEnabled && styles.soundToggleActive]}
          onPress={() => setSoundEnabled(!soundEnabled)}
        >
          <Text style={styles.soundToggleText}>
            {soundEnabled ? '🔊 Звук ВКЛ' : '🔇 Звук ВЫКЛ'}
          </Text>
        </TouchableOpacity>
      </View>

      {/* История температур */}
      <ScrollView style={styles.history}>
        <Text style={styles.historyTitle}>История (последние 20):</Text>
        {temperatureHistory.map((item, index) => (
          <Text 
            key={index} 
            style={[
              styles.historyItem,
              parseFloat(item.temp) > maxTemp && styles.historyItemHigh,
              parseFloat(item.temp) < minTemp && styles.historyItemLow
            ]}
          >
            {item.time}: {item.temp}°C
            {parseFloat(item.temp) > maxTemp && ' 🔥'}
            {parseFloat(item.temp) < minTemp && ' ❄️'}
          </Text>
        ))}
      </ScrollView>

      {/* Кнопки управления */}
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
  tempHigh: {
    color: '#ff6b6b',
  },
  tempLow: {
    color: '#4fc3f7',
  },
  warning: {
    fontSize: 24,
    color: '#ff6b6b',
    textAlign: 'center',
    marginTop: 10,
    fontWeight: 'bold',
  },
  thresholdCard: {
    backgroundColor: '#16213e',
    borderRadius: 15,
    padding: 20,
    marginBottom: 20,
  },
  thresholdRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: 15,
  },
  label: {
    fontSize: 16,
    color: '#94a3b8',
  },
  buttonRow: {
    flexDirection: 'row',
    gap: 10,
  },
  soundToggle: {
    backgroundColor: '#0f3460',
    padding: 15,
    borderRadius: 10,
    alignItems: 'center',
    marginTop: 10,
  },
  soundToggleActive: {
    backgroundColor: '#00d4ff',
  },
  soundToggleText: {
    fontSize: 16,
    color: '#fff',
    fontWeight: 'bold',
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
  historyItemHigh: {
    color: '#ff6b6b',
    fontWeight: 'bold',
  },
  historyItemLow: {
    color: '#4fc3f7',
    fontWeight: 'bold',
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
});
