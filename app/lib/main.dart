import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/material.dart';

import 'screens/webview_screen.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Firebase.initializeApp();
  runApp(const TtwijangApp());
}

class TtwijangApp extends StatelessWidget {
  const TtwijangApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: '뛰장',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorSchemeSeed: const Color(0xFF061DA1),
        scaffoldBackgroundColor: Colors.white,
      ),
      home: const WebViewScreen(),
    );
  }
}
